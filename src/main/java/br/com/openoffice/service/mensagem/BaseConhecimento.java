package br.com.openoffice.service.mensagem;

import br.com.openoffice.config.EspacoConfig;
import br.com.openoffice.enums.TipoPlano;
import br.com.openoffice.model.enderecofiscal.Correspondencia;
import br.com.openoffice.model.enderecofiscal.EmpresaDomiciliada;
import br.com.openoffice.model.espaco.Espaco;
import br.com.openoffice.model.mensagem.Conversa;
import br.com.openoffice.model.mensagem.OrigemContato;
import br.com.openoffice.model.pessoa.Membro;
import br.com.openoffice.model.reserva.Reserva;
import br.com.openoffice.repository.CorrespondenciaRepository;
import br.com.openoffice.repository.EmpresaDomiciliadaRepository;
import br.com.openoffice.repository.ReservaRepository;
import br.com.openoffice.repository.UsuarioRepository;
import br.com.openoffice.service.EspacoService;
import br.com.openoffice.service.ReservaService;
import br.com.openoffice.service.dto.AgendaDia;
import br.com.openoffice.util.Formatador;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * A "constituição" do atendente: tudo o que a IA pode afirmar sai daqui (dados do espaço,
 * preços, planos, disponibilidade real da agenda e a situação do contato). Fora disso,
 * a IA não inventa: chama a equipe.
 */
@Component
public class BaseConhecimento {

    private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM");
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");

    private final EspacoConfig espaco;
    private final EspacoService espacos;
    private final ReservaService reservas;
    private final ReservaRepository reservaRepo;
    private final UsuarioRepository usuarios;
    private final EmpresaDomiciliadaRepository empresas;
    private final CorrespondenciaRepository correspondencias;
    private final Clock relogio;

    public BaseConhecimento(EspacoConfig espaco, EspacoService espacos, ReservaService reservas,
                            ReservaRepository reservaRepo, UsuarioRepository usuarios,
                            EmpresaDomiciliadaRepository empresas, CorrespondenciaRepository correspondencias,
                            Clock relogio) {
        this.espaco = espaco;
        this.espacos = espacos;
        this.reservas = reservas;
        this.reservaRepo = reservaRepo;
        this.usuarios = usuarios;
        this.empresas = empresas;
        this.correspondencias = correspondencias;
        this.relogio = relogio;
    }

    public EspacoConfig getEspaco() {
        return espaco;
    }

    public String servicos() {
        StringBuilder sb = new StringBuilder();
        sb.append("Espaços para reserva:\n");
        for (Espaco e : espacos.listarAtivos()) {
            sb.append("- ").append(e.getNome()).append(" (").append(e.getTipo().getDescricao())
                    .append(", até ").append(e.getCapacidade()).append(e.getCapacidade() == 1 ? " pessoa" : " pessoas")
                    .append("): ").append(e.getPrecoHora().signum() == 0 ? "incluída nos planos de coworking"
                            : Formatador.moeda(e.getPrecoHora()) + "/hora").append("\n");
        }
        sb.append("Planos de coworking:\n");
        for (TipoPlano p : TipoPlano.values()) {
            sb.append("- ").append(p.getDescricao()).append(": ").append(Formatador.moeda(p.getPreco()))
                    .append(" ").append(p.getPeriodo()).append(". ").append(String.join("; ", p.getBeneficios()))
                    .append("\n");
        }
        return sb.toString();
    }

    public String enderecoFiscal() {
        return "Endereço para empresas:\n"
                + "- Endereço comercial: " + Formatador.moeda(espaco.getPrecoEnderecoComercial())
                + "/mês. Para usar o endereço em cartão, site e correspondência, sem registrar o CNPJ.\n"
                + "- Endereço fiscal: " + Formatador.moeda(espaco.getPrecoEnderecoFiscal())
                + "/mês. Registro do CNPJ no nosso endereço, recebimento de correspondência com aviso na hora pelo "
                + "WhatsApp, código de retirada e digitalização sob pedido.\n"
                + "- Escritório flexível: " + Formatador.moeda(espaco.getPrecoPlanoFlexivel())
                + "/mês. Endereço fiscal + acesso ao coworking.\n"
                + "Serve para MEI e empresas de serviço sem estoque e sem atendimento presencial frequente. "
                + "Documentos: cartão CNPJ ou CCMEI, documento do responsável e contrato com autorização de uso "
                + "do endereço para fins fiscais. Inscrição estadual depende da análise da SEFAZ e do contador.";
    }

    /** Horários livres de cada espaço no dia, em faixas: "Sala Ágora: 14h-16h, 18h-22h". */
    public String disponibilidade(LocalDate dia) {
        LocalDateTime agora = LocalDateTime.now(relogio);
        AgendaDia agenda = reservas.agenda(dia, null);
        List<String> linhas = new ArrayList<>();
        for (AgendaDia.Linha l : agenda.linhas()) {
            List<Integer> livres = l.celulas().stream()
                    .filter(AgendaDia.Celula::isLivre)
                    .map(AgendaDia.Celula::hora)
                    .filter(h -> !dia.equals(agora.toLocalDate()) || h > agora.getHour())
                    .toList();
            linhas.add(l.espaco().getNome() + ": " + (livres.isEmpty() ? "sem horário livre" : faixas(livres)));
        }
        return String.join("\n", linhas);
    }

    static String faixas(List<Integer> horas) {
        List<String> partes = new ArrayList<>();
        int inicio = horas.get(0);
        int anterior = inicio;
        for (int i = 1; i <= horas.size(); i++) {
            Integer h = i < horas.size() ? horas.get(i) : null;
            if (h != null && h == anterior + 1) {
                anterior = h;
                continue;
            }
            partes.add(inicio + "h-" + (anterior + 1) + "h");
            if (h != null) {
                inicio = h;
                anterior = h;
            }
        }
        return String.join(", ", partes);
    }

    public Optional<Membro> membroDe(Conversa c) {
        if (c.getOrigem() != OrigemContato.MEMBRO || c.getReferenciaId() == null) {
            return Optional.empty();
        }
        return usuarios.buscarPorId(c.getReferenciaId()).filter(Membro.class::isInstance).map(Membro.class::cast);
    }

    public Optional<EmpresaDomiciliada> empresaDe(Conversa c) {
        if (c.getOrigem() != OrigemContato.EMPRESA || c.getReferenciaId() == null) {
            return Optional.empty();
        }
        return empresas.buscarPorId(c.getReferenciaId());
    }

    public List<Correspondencia> pendentesDaEmpresa(String empresaId) {
        return correspondencias.daEmpresa(empresaId).stream().filter(x -> x.getStatus().isPendente()).toList();
    }

    public List<Reserva> proximasDoMembro(String membroId) {
        LocalDateTime agora = LocalDateTime.now(relogio);
        return reservaRepo.listarTodos().stream()
                .filter(r -> membroId.equals(r.getMembroId()) && r.isAtiva() && r.getFim().isAfter(agora))
                .sorted(Comparator.comparing(Reserva::getInicio))
                .limit(3)
                .toList();
    }

    /** O que sabemos sobre quem está falando (para a IA personalizar a resposta). */
    public String contextoDoContato(Conversa c) {
        LocalDate hoje = LocalDate.now(relogio);
        StringBuilder sb = new StringBuilder("Contato: ").append(c.getNome()).append(" (")
                .append(c.getOrigem().getDescricao()).append(").\n");
        membroDe(c).ifPresent(m -> {
            sb.append("É membro. Plano atual: ")
                    .append(m.getPlanoAtual(hoje).map(TipoPlano::getDescricao).orElse("nenhum plano ativo"))
                    .append(".\n");
            List<Reserva> prox = proximasDoMembro(m.getId());
            if (!prox.isEmpty()) {
                sb.append("Próximas reservas:\n");
                prox.forEach(r -> sb.append("- ").append(r.getEspacoNome()).append(" em ")
                        .append(r.getInicio().format(DIA)).append(" das ").append(r.getInicio().format(HORA))
                        .append(" às ").append(r.getFim().format(HORA)).append("\n"));
            }
        });
        empresaDe(c).ifPresent(e -> {
            sb.append("Representa a empresa ").append(e.getRazaoSocial()).append(" (CNPJ ").append(e.getCnpj())
                    .append("), cliente de ").append(e.getPlano().getDescricao().toLowerCase())
                    .append(". Situação: ").append(e.getStatus().getDescricao()).append(".\n");
            List<Correspondencia> pend = pendentesDaEmpresa(e.getId());
            if (pend.isEmpty()) {
                sb.append("Nenhuma correspondência aguardando retirada.\n");
            } else {
                sb.append("Correspondências aguardando retirada:\n");
                pend.forEach(x -> sb.append("- De ").append(x.getRemetente()).append(" (")
                        .append(x.getTipo().getDescricao()).append("), recebida em ")
                        .append(x.getRecebidaEm().format(DIA)).append(". Código de retirada: ")
                        .append(x.getCodigoRetirada()).append("\n"));
            }
        });
        return sb.toString();
    }

    /** Texto completo entregue ao modelo de IA como instrução de sistema. */
    public String instrucoesParaIa(Conversa c) {
        LocalDate hoje = LocalDate.now(relogio);
        return "Você é o atendente virtual do " + espaco.getNome() + ", um coworking em Teresina-PI, "
                + "respondendo pelo WhatsApp.\n\n"
                + "Como responder:\n"
                + "- Português do Brasil, tom cordial e direto, tratando por \"você\".\n"
                + "- Mensagens curtas, de WhatsApp: no máximo 5 linhas, sem títulos e sem markdown. "
                + "Para destacar, use *asteriscos* como no WhatsApp.\n"
                + "- Faça uma pergunta por vez.\n"
                + "- Use SOMENTE as informações abaixo. Se não souber, diga que vai confirmar com a equipe. "
                + "Nunca invente preço, promoção, horário ou regra.\n"
                + "- Objetivo: tirar a dúvida e levar o contato para uma visita, uma reserva ou a contratação.\n"
                + "- Para reservar, o membro usa o site do espaço (agenda com horários livres e pagamento). "
                + "Quem ainda não é membro pode fazer o cadastro no site ou agendar uma visita.\n"
                + "- Assuntos jurídicos ou contábeis (ex.: se a prefeitura aceita o CNAE): oriente a confirmar "
                + "com o contador.\n\n"
                + "Dados do espaço:\n"
                + "Nome: " + espaco.getNome() + "\nEndereço: " + espaco.getEndereco()
                + "\nHorário de atendimento: " + espaco.getHorario()
                + "\nWhatsApp: " + espaco.getWhatsapp() + "\n"
                + (espaco.getInformacoesExtras().isBlank() ? "" : espaco.getInformacoesExtras() + "\n")
                + "\n" + servicos() + "\n" + enderecoFiscal() + "\n\n"
                + "Horários livres hoje (" + hoje.format(DIA) + "):\n" + disponibilidade(hoje) + "\n"
                + "Horários livres amanhã (" + hoje.plusDays(1).format(DIA) + "):\n" + disponibilidade(hoje.plusDays(1))
                + "\n\n" + contextoDoContato(c)
                + "\nAgora: " + Formatador.dataHora(LocalDateTime.now(relogio)) + ".";
    }
}
