package br.com.openoffice.service.mensagem;

import br.com.openoffice.exception.DadosInvalidosException;
import br.com.openoffice.exception.RecursoNaoEncontradoException;
import br.com.openoffice.model.enderecofiscal.Correspondencia;
import br.com.openoffice.model.enderecofiscal.EmpresaDomiciliada;
import br.com.openoffice.model.enderecofiscal.StatusCorrespondencia;
import br.com.openoffice.model.mensagem.AutorMensagem;
import br.com.openoffice.model.mensagem.Conversa;
import br.com.openoffice.model.mensagem.Mensagem;
import br.com.openoffice.model.mensagem.OrigemContato;
import br.com.openoffice.model.pessoa.Membro;
import br.com.openoffice.model.reserva.Reserva;
import br.com.openoffice.repository.ConversaRepository;
import br.com.openoffice.repository.CorrespondenciaRepository;
import br.com.openoffice.repository.EmpresaDomiciliadaRepository;
import br.com.openoffice.repository.UsuarioRepository;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Central de mensagens: o "WhatsApp dentro do sistema". Toda mensagem que entra ou sai passa
 * por aqui, seja do cliente, da IA, da equipe ou dos avisos automáticos (reserva, correspondência,
 * cobrança). Assim a recepção vê tudo num lugar só, em vez de celular + planilha + CRM.
 */
@Service
public class CentralMensagensService {

    private static final Logger log = LoggerFactory.getLogger(CentralMensagensService.class);
    private static final DateTimeFormatter DIA_HORA = DateTimeFormatter.ofPattern("dd/MM 'às' HH:mm");
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");

    private final ConversaRepository conversas;
    private final UsuarioRepository usuarios;
    private final EmpresaDomiciliadaRepository empresas;
    private final CorrespondenciaRepository correspondencias;
    private final AtendenteIA atendente;
    private final GatewayWhatsApp whatsapp;
    private final Clock relogio;
    private final boolean respostaAssincrona;
    private final ExecutorService fila = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "atendente-ia");
        t.setDaemon(true);
        return t;
    });
    /** Conversas em que a IA está "digitando" (para o simulador mostrar). */
    private final Set<String> digitando = ConcurrentHashMap.newKeySet();

    public CentralMensagensService(ConversaRepository conversas, UsuarioRepository usuarios,
                                   EmpresaDomiciliadaRepository empresas, CorrespondenciaRepository correspondencias,
                                   AtendenteIA atendente, GatewayWhatsApp whatsapp, Clock relogio,
                                   @Value("${mensagens.resposta-assincrona:true}") boolean respostaAssincrona) {
        this.conversas = conversas;
        this.usuarios = usuarios;
        this.empresas = empresas;
        this.correspondencias = correspondencias;
        this.atendente = atendente;
        this.whatsapp = whatsapp;
        this.relogio = relogio;
        this.respostaAssincrona = respostaAssincrona;
    }

    @PreDestroy
    void encerrar() {
        fila.shutdownNow();
    }

    private LocalDateTime agora() {
        return LocalDateTime.now(relogio);
    }

    // ---------- Entrada: mensagem do cliente ----------

    /** Mensagem que chegou do cliente (pelo webhook do WhatsApp ou pelo simulador). */
    public Conversa receberDoCliente(String telefone, String nomeInformado, String texto) {
        if (texto == null || texto.isBlank()) {
            throw new DadosInvalidosException("Mensagem vazia.");
        }
        Conversa conversa;
        boolean responder;
        synchronized (this) {
            conversa = encontrarOuCriar(telefone, nomeInformado);
            conversa.adicionar(new Mensagem(AutorMensagem.CLIENTE, texto.trim(), agora()));
            confirmarAvisosDeCorrespondencia(conversa);
            responder = conversa.isIaAtiva();
            if (responder && AtendenteRegras.pedeHumano(texto)) {
                conversa.pausarIa();
                conversa.pedirAtencao("Pediu para falar com uma pessoa");
                registrarSaida(conversa, AutorMensagem.IA,
                        "Certo! Já chamei alguém da nossa equipe, que vai continuar o atendimento por aqui em instantes.");
                responder = false;
            } else if (AtendenteRegras.pedeVisita(texto)) {
                conversa.pedirAtencao("Quer agendar uma visita");
            }
            conversas.salvar(conversa);
        }
        if (responder) {
            String id = conversa.getId();
            digitando.add(id);
            if (respostaAssincrona) {
                fila.submit(() -> responderComIa(id));
            } else {
                responderComIa(id);
            }
        }
        return conversa;
    }

    private void responderComIa(String conversaId) {
        try {
            Conversa snapshot = buscar(conversaId);
            String resposta = atendente.responder(snapshot);
            synchronized (this) {
                Conversa atual = buscar(conversaId);
                if (atual.isIaAtiva()) {
                    registrarSaida(atual, AutorMensagem.IA, resposta);
                    conversas.salvar(atual);
                }
            }
        } catch (RuntimeException e) {
            log.warn("Não foi possível responder a conversa {}: {}", conversaId, e.getMessage());
        } finally {
            digitando.remove(conversaId);
        }
    }

    /** Qualquer resposta da empresa depois de um aviso confirma que ela viu a correspondência. */
    private void confirmarAvisosDeCorrespondencia(Conversa conversa) {
        if (conversa.getOrigem() != OrigemContato.EMPRESA || conversa.getReferenciaId() == null) {
            return;
        }
        for (Correspondencia c : correspondencias.daEmpresa(conversa.getReferenciaId())) {
            if (c.getStatus() == StatusCorrespondencia.AVISADA) {
                c.confirmar(agora());
                correspondencias.salvar(c);
            }
        }
    }

    private Conversa encontrarOuCriar(String telefone, String nomeInformado) {
        String digitos = Conversa.normalizarTelefone(telefone);
        if (digitos.length() < 10) {
            throw new DadosInvalidosException("Telefone inválido: informe o DDD e o número.");
        }
        Optional<Conversa> existente = conversas.porTelefone(digitos);
        if (existente.isPresent()) {
            return existente.get();
        }
        Optional<EmpresaDomiciliada> empresa = empresas.porWhatsapp(digitos);
        if (empresa.isPresent()) {
            return new Conversa(empresa.get().getResponsavel() + " · " + empresa.get().getRazaoSocial(), digitos,
                    OrigemContato.EMPRESA, empresa.get().getId(), agora());
        }
        Optional<Membro> membro = usuarios.listarTodos().stream()
                .filter(Membro.class::isInstance).map(Membro.class::cast)
                .filter(m -> Conversa.normalizarTelefone(m.getTelefone()).equals(digitos))
                .findFirst();
        if (membro.isPresent()) {
            return new Conversa(membro.get().getNome(), digitos, OrigemContato.MEMBRO, membro.get().getId(), agora());
        }
        String nome = nomeInformado == null || nomeInformado.isBlank() ? "Contato " + digitos.substring(digitos.length() - 4)
                : nomeInformado.trim();
        return new Conversa(nome, digitos, OrigemContato.LEAD, null, agora());
    }

    // ---------- Saída: equipe, IA e avisos automáticos ----------

    private void registrarSaida(Conversa conversa, AutorMensagem autor, String texto) {
        conversa.adicionar(new Mensagem(autor, texto, agora()));
        whatsapp.enviarTexto(conversa.getTelefone(), texto);
    }

    /** A recepção respondeu pelo sistema. A IA pausa nessa conversa até ser devolvida. */
    public synchronized void responderPelaEquipe(String conversaId, String texto) {
        if (texto == null || texto.isBlank()) {
            throw new DadosInvalidosException("Escreva a mensagem antes de enviar.");
        }
        Conversa c = buscar(conversaId);
        c.pausarIa();
        c.marcarComoLida();
        c.resolverAtencao();
        registrarSaida(c, AutorMensagem.EQUIPE, texto.trim());
        conversas.salvar(c);
    }

    /** Aviso automático do sistema para um contato (cria a conversa se ainda não existir). */
    public synchronized Conversa avisar(String telefone, String nome, OrigemContato origem, String referenciaId,
                                        String texto) {
        Conversa c = encontrarOuCriar(telefone, nome);
        if (c.getOrigem() == OrigemContato.LEAD && origem != OrigemContato.LEAD) {
            c.vincular(origem, referenciaId, nome);
        }
        registrarSaida(c, AutorMensagem.SISTEMA, texto);
        conversas.salvar(c);
        return c;
    }

    public synchronized void devolverParaIa(String conversaId) {
        Conversa c = buscar(conversaId);
        c.retomarIa();
        conversas.salvar(c);
    }

    public synchronized void pausarIa(String conversaId) {
        Conversa c = buscar(conversaId);
        c.pausarIa();
        conversas.salvar(c);
    }

    public synchronized void marcarComoLida(String conversaId) {
        Conversa c = buscar(conversaId);
        if (c.getNaoLidas() > 0) {
            c.marcarComoLida();
            conversas.salvar(c);
        }
    }

    public synchronized void resolverAtencao(String conversaId) {
        Conversa c = buscar(conversaId);
        c.resolverAtencao();
        conversas.salvar(c);
    }

    // ---------- Avisos de reserva (evento publicado pelo ReservaService) ----------

    @EventListener
    public void aoMudarReserva(AvisoReserva aviso) {
        Reserva r = aviso.reserva();
        if (r.getMembroId() == null) {
            return;
        }
        usuarios.buscarPorId(r.getMembroId()).filter(Membro.class::isInstance).map(Membro.class::cast)
                .filter(m -> Conversa.normalizarTelefone(m.getTelefone()).length() >= 10)
                .ifPresent(m -> {
                    String quando = r.getInicio().format(DIA_HORA) + " até " + r.getFim().format(HORA);
                    String texto = switch (aviso.tipo()) {
                        case CONFIRMADA -> "Olá, " + m.getPrimeiroNome() + "! Sua reserva está confirmada: *"
                                + r.getEspacoNome() + "*, " + quando + ". Te esperamos!";
                        case CANCELADA_PELA_ADMINISTRACAO -> "Olá, " + m.getPrimeiroNome() + ". Sua reserva de "
                                + r.getEspacoNome() + " em " + quando + " foi cancelada pela administração, com "
                                + "reembolso integral." + (aviso.motivo() == null || aviso.motivo().isBlank() ? ""
                                : " Motivo: " + aviso.motivo().trim());
                    };
                    avisar(m.getTelefone(), m.getNome(), OrigemContato.MEMBRO, m.getId(), texto);
                });
    }

    // ---------- Consultas ----------

    public Conversa buscar(String id) {
        return conversas.buscarPorId(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Conversa " + id + " não encontrada."));
    }

    public Optional<Conversa> porTelefone(String telefone) {
        return conversas.porTelefone(telefone);
    }

    public List<Conversa> recentes() {
        return conversas.recentes();
    }

    public int totalNaoLidas() {
        return conversas.listarTodos().stream().mapToInt(Conversa::getNaoLidas).sum();
    }

    public long precisandoAtencao() {
        return conversas.filtrar(c -> c.getPrecisaAtencao() != null).size();
    }

    /** Número que muda sempre que chega ou sai uma mensagem (a tela usa para se atualizar sozinha). */
    public long versao() {
        return conversas.listarTodos().stream().mapToLong(c -> c.getMensagens().size()).sum()
                + conversas.listarTodos().stream().mapToLong(Conversa::getNaoLidas).sum() * 1000L;
    }

    public boolean isDigitando(String conversaId) {
        return conversaId != null && digitando.contains(conversaId);
    }

    public boolean isIaConectada() {
        return atendente.isIaConectada();
    }

    public boolean isWhatsappConectado() {
        return whatsapp.isConectado();
    }
}
