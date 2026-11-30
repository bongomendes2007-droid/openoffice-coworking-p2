package br.com.openoffice.service;

import br.com.openoffice.config.EspacoConfig;
import br.com.openoffice.exception.DadosInvalidosException;
import br.com.openoffice.exception.RecursoNaoEncontradoException;
import br.com.openoffice.model.enderecofiscal.Correspondencia;
import br.com.openoffice.model.enderecofiscal.EmpresaDomiciliada;
import br.com.openoffice.model.enderecofiscal.PlanoEndereco;
import br.com.openoffice.model.enderecofiscal.StatusEmpresa;
import br.com.openoffice.model.enderecofiscal.TipoCorrespondencia;
import br.com.openoffice.model.mensagem.OrigemContato;
import br.com.openoffice.repository.CorrespondenciaRepository;
import br.com.openoffice.repository.EmpresaDomiciliadaRepository;
import br.com.openoffice.service.mensagem.CentralMensagensService;
import br.com.openoffice.util.Dinheiro;
import br.com.openoffice.util.Formatador;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;

/**
 * Endereço fiscal: empresas que registram o CNPJ no coworking, as correspondências que chegam
 * para elas e a cobrança mensal. Cada etapa avisa a empresa no WhatsApp e fica registrada com
 * data e hora (prova de que o coworking avisou).
 */
@Service
public class EnderecoFiscalService {

    private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    /** Dias de atraso a partir dos quais a empresa passa a constar como inadimplente. */
    public static final int TOLERANCIA_ATRASO_DIAS = 5;
    /** Prazo dado à empresa para trocar o endereço do CNPJ quando o contrato termina. */
    public static final int PRAZO_DESLIGAMENTO_DIAS = 30;

    private final EmpresaDomiciliadaRepository empresas;
    private final CorrespondenciaRepository correspondencias;
    private final CentralMensagensService central;
    private final AuditoriaService auditoria;
    private final EspacoConfig espaco;
    private final Clock relogio;
    private final SecureRandom aleatorio = new SecureRandom();

    public EnderecoFiscalService(EmpresaDomiciliadaRepository empresas, CorrespondenciaRepository correspondencias,
                                 CentralMensagensService central, AuditoriaService auditoria, EspacoConfig espaco,
                                 Clock relogio) {
        this.empresas = empresas;
        this.correspondencias = correspondencias;
        this.central = central;
        this.auditoria = auditoria;
        this.espaco = espaco;
        this.relogio = relogio;
    }

    private LocalDateTime agora() {
        return LocalDateTime.now(relogio);
    }

    public BigDecimal precoDo(PlanoEndereco plano) {
        return switch (plano) {
            case COMERCIAL -> espaco.getPrecoEnderecoComercial();
            case FISCAL -> espaco.getPrecoEnderecoFiscal();
            case FLEXIVEL -> espaco.getPrecoPlanoFlexivel();
        };
    }

    // ---------- Empresas ----------

    public EmpresaDomiciliada cadastrar(String razaoSocial, String cnpj, String responsavel, String whatsapp,
                                        String email, PlanoEndereco plano, int diaVencimento) {
        PlanoEndereco p = plano == null ? PlanoEndereco.FISCAL : plano;
        EmpresaDomiciliada e = new EmpresaDomiciliada(razaoSocial, cnpj, responsavel, whatsapp, email, p,
                precoDo(p), diaVencimento, agora().toLocalDate());
        if (empresas.existeCnpj(e.getCnpj())) {
            throw new DadosInvalidosException("Já existe uma empresa ativa com o CNPJ " + e.getCnpj() + ".");
        }
        empresas.salvar(e);
        auditoria.registrar("admin", "Empresa " + e.getId() + " (" + e.getRazaoSocial() + ") cadastrada no "
                + p.getDescricao().toLowerCase());
        central.avisar(e.getWhatsapp(), e.getResponsavel() + " · " + e.getRazaoSocial(), OrigemContato.EMPRESA,
                e.getId(), "Olá, " + primeiroNome(e.getResponsavel()) + "! A *" + e.getRazaoSocial()
                        + "* agora está com " + p.getDescricao().toLowerCase() + " no " + espaco.getNome() + ".\n"
                        + "Endereço para o registro: " + espaco.getEndereco() + ".\n"
                        + "Toda correspondência que chegar será avisada aqui, na hora, com um código de retirada.");
        return e;
    }

    public EmpresaDomiciliada buscar(String id) {
        return empresas.buscarPorId(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Empresa " + id + " não encontrada."));
    }

    public List<EmpresaDomiciliada> listar() {
        atualizarInadimplencia();
        return empresas.listarTodos().stream()
                .sorted(Comparator.comparing((EmpresaDomiciliada e) -> prioridade(e.getStatus()))
                        .thenComparing(EmpresaDomiciliada::getRazaoSocial))
                .toList();
    }

    public List<EmpresaDomiciliada> noEndereco() {
        return listar().stream().filter(e -> e.getStatus().isNoEndereco()).toList();
    }

    /** Passa para inadimplente quem está com a mensalidade atrasada além da tolerância. */
    public void atualizarInadimplencia() {
        LocalDate hoje = agora().toLocalDate();
        for (EmpresaDomiciliada e : empresas.listarTodos()) {
            if (e.getStatus() == StatusEmpresa.ATIVA && e.diasEmAtraso(hoje) > TOLERANCIA_ATRASO_DIAS) {
                e.marcarInadimplente(agora());
                empresas.salvar(e);
            }
        }
    }

    public void registrarPagamento(String empresaId) {
        EmpresaDomiciliada e = buscar(empresaId);
        e.registrarPagamento(agora());
        empresas.salvar(e);
        auditoria.registrar("admin", "Mensalidade de " + e.getRazaoSocial() + " registrada como paga");
        central.avisar(e.getWhatsapp(), e.getResponsavel(), OrigemContato.EMPRESA, e.getId(),
                "Pagamento recebido! A mensalidade da *" + e.getRazaoSocial() + "* está em dia até "
                        + e.getPagoAte().format(DIA) + ". Obrigado!");
    }

    public void enviarLembreteCobranca(String empresaId) {
        EmpresaDomiciliada e = buscar(empresaId);
        long atraso = e.diasEmAtraso(agora().toLocalDate());
        String texto = atraso > 0
                ? "Olá, " + primeiroNome(e.getResponsavel()) + ". A mensalidade do " + e.getPlano().getDescricao()
                + " da *" + e.getRazaoSocial() + "* (" + Formatador.moeda(e.getMensalidade()) + ") está em aberto há "
                + atraso + (atraso == 1 ? " dia" : " dias") + ". Posso enviar o Pix para regularizar?"
                : "Olá, " + primeiroNome(e.getResponsavel()) + ". Lembrete: a mensalidade da *" + e.getRazaoSocial()
                + "* (" + Formatador.moeda(e.getMensalidade()) + ") vence no dia " + e.getDiaVencimento()
                + ". Quer receber o Pix por aqui?";
        central.avisar(e.getWhatsapp(), e.getResponsavel(), OrigemContato.EMPRESA, e.getId(), texto);
        auditoria.registrar("admin", "Lembrete de cobrança enviado para " + e.getRazaoSocial());
    }

    public void iniciarDesligamento(String empresaId) {
        EmpresaDomiciliada e = buscar(empresaId);
        e.iniciarDesligamento(agora());
        empresas.salvar(e);
        LocalDate limite = agora().toLocalDate().plusDays(PRAZO_DESLIGAMENTO_DIAS);
        central.avisar(e.getWhatsapp(), e.getResponsavel(), OrigemContato.EMPRESA, e.getId(),
                "Comunicado: o contrato de " + e.getPlano().getDescricao().toLowerCase() + " da *" + e.getRazaoSocial()
                        + "* está sendo encerrado. Pedimos que o endereço do CNPJ seja alterado até "
                        + limite.format(DIA) + ". Depois dessa data, as correspondências serão devolvidas ao remetente. "
                        + "Qualquer dúvida, estamos à disposição.");
        auditoria.registrar("admin", "Desligamento iniciado para " + e.getRazaoSocial() + " (prazo "
                + limite.format(DIA) + ")");
    }

    // ---------- Correspondência ----------

    public Correspondencia registrarCorrespondencia(String empresaId, String remetente, TipoCorrespondencia tipo,
                                                    String observacao) {
        EmpresaDomiciliada e = buscar(empresaId);
        if (!e.getStatus().isNoEndereco()) {
            throw new DadosInvalidosException(e.getRazaoSocial() + " não usa mais o endereço. Devolva ao remetente.");
        }
        String codigo = String.format("%04d", aleatorio.nextInt(10000));
        Correspondencia c = new Correspondencia(e, remetente, tipo, observacao, codigo, agora());
        correspondencias.salvar(c);
        avisarCorrespondencia(e, c);
        auditoria.registrar("recepção", "Correspondência " + c.getId() + " de " + c.getRemetente() + " para "
                + e.getRazaoSocial() + (c.getTipo().isUrgente() ? " (URGENTE)" : ""));
        return c;
    }

    private void avisarCorrespondencia(EmpresaDomiciliada e, Correspondencia c) {
        String texto = c.getTipo().isUrgente()
                ? "⚠️ *Correspondência urgente* para a *" + e.getRazaoSocial() + "*: chegou uma correspondência de *"
                + c.getRemetente() + "* (" + c.getTipo().getDescricao().toLowerCase() + "). Esse tipo costuma ter "
                + "prazo. Código de retirada: *" + c.getCodigoRetirada() + "*. Responda esta mensagem para confirmar "
                + "que recebeu o aviso, ou peça a digitalização."
                : "📬 Chegou uma correspondência de *" + c.getRemetente() + "* para a *" + e.getRazaoSocial()
                + "*. Código de retirada: *" + c.getCodigoRetirada() + "*. Se preferir, posso digitalizar e enviar "
                + "por aqui.";
        central.avisar(e.getWhatsapp(), e.getResponsavel(), OrigemContato.EMPRESA, e.getId(), texto);
        c.registrarAviso(agora());
        correspondencias.salvar(c);
    }

    public void reenviarAviso(String correspondenciaId) {
        Correspondencia c = buscarCorrespondencia(correspondenciaId);
        if (!c.getStatus().isPendente()) {
            throw new DadosInvalidosException("Esta correspondência já foi finalizada.");
        }
        avisarCorrespondencia(buscar(c.getEmpresaId()), c);
    }

    public Correspondencia registrarRetirada(String correspondenciaId, String codigo, String quem) {
        Correspondencia c = buscarCorrespondencia(correspondenciaId);
        c.retirar(codigo, quem, agora());
        correspondencias.salvar(c);
        EmpresaDomiciliada e = buscar(c.getEmpresaId());
        central.avisar(e.getWhatsapp(), e.getResponsavel(), OrigemContato.EMPRESA, e.getId(),
                "Retirada registrada: a correspondência de " + c.getRemetente() + " foi entregue para "
                        + c.getRetiradaPor() + " em " + Formatador.dataHora(c.getFinalizadaEm()) + ".");
        auditoria.registrar("recepção", "Correspondência " + c.getId() + " retirada por " + c.getRetiradaPor());
        return c;
    }

    public Correspondencia digitalizar(String correspondenciaId) {
        Correspondencia c = buscarCorrespondencia(correspondenciaId);
        c.digitalizar(agora());
        correspondencias.salvar(c);
        EmpresaDomiciliada e = buscar(c.getEmpresaId());
        central.avisar(e.getWhatsapp(), e.getResponsavel(), OrigemContato.EMPRESA, e.getId(),
                "A correspondência de " + c.getRemetente() + " foi digitalizada e enviada para "
                        + (e.getEmail().isBlank() ? "o seu e-mail" : e.getEmail())
                        + ". O original fica guardado na recepção por 30 dias.");
        return c;
    }

    public Correspondencia buscarCorrespondencia(String id) {
        return correspondencias.buscarPorId(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Correspondência " + id + " não encontrada."));
    }

    public List<Correspondencia> pendentes() {
        return correspondencias.pendentes();
    }

    public List<Correspondencia> historico(int quantidade) {
        return correspondencias.recentes().stream().filter(c -> !c.getStatus().isPendente()).limit(quantidade).toList();
    }

    public List<Correspondencia> daEmpresa(String empresaId) {
        return correspondencias.daEmpresa(empresaId);
    }

    // ---------- Números do painel ----------

    public record Resumo(long empresasNoEndereco, long inadimplentes, long emDesligamento, BigDecimal receitaMensal,
                         long correspondenciasPendentes, long urgentesSemConfirmacao, long avisosNoMes) {
    }

    public Resumo resumo() {
        List<EmpresaDomiciliada> todas = listar();
        LocalDateTime inicioMes = agora().toLocalDate().withDayOfMonth(1).atStartOfDay();
        List<Correspondencia> pend = correspondencias.pendentes();
        return new Resumo(
                todas.stream().filter(e -> e.getStatus().isNoEndereco()).count(),
                todas.stream().filter(e -> e.getStatus() == StatusEmpresa.INADIMPLENTE).count(),
                todas.stream().filter(e -> e.getStatus() == StatusEmpresa.EM_DESLIGAMENTO).count(),
                todas.stream().filter(e -> e.getStatus() == StatusEmpresa.ATIVA
                                || e.getStatus() == StatusEmpresa.INADIMPLENTE)
                        .map(EmpresaDomiciliada::getMensalidade).reduce(Dinheiro.ZERO, BigDecimal::add),
                pend.size(),
                pend.stream().filter(Correspondencia::isUrgenteSemConfirmacao).count(),
                correspondencias.filtrar(c -> c.getAvisadaEm() != null && !c.getAvisadaEm().isBefore(inicioMes))
                        .stream().mapToInt(Correspondencia::getAvisosEnviados).sum());
    }

    /** Quem precisa de ação aparece primeiro na lista. */
    private static int prioridade(StatusEmpresa status) {
        return switch (status) {
            case INADIMPLENTE -> 0;
            case EM_DESLIGAMENTO -> 1;
            case ATIVA -> 2;
            case ENCERRADA -> 3;
        };
    }

    private static String primeiroNome(String nome) {
        return nome == null ? "" : nome.trim().split("\\s+")[0];
    }
}
