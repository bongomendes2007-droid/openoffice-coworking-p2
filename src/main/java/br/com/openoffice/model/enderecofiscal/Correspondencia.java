package br.com.openoffice.model.enderecofiscal;

import br.com.openoffice.exception.DadosInvalidosException;
import br.com.openoffice.model.Entidade;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * Correspondência recebida na recepção em nome de uma empresa domiciliada.
 * Guarda a data e a hora de cada etapa: é a prova de que o coworking avisou.
 */
public class Correspondencia extends Entidade {

    private String empresaId;
    private String empresaNome;
    private String remetente;
    private TipoCorrespondencia tipo;
    private String observacao;
    private StatusCorrespondencia status = StatusCorrespondencia.AVISADA;
    private String codigoRetirada;
    private LocalDateTime recebidaEm;
    private LocalDateTime avisadaEm;
    private LocalDateTime confirmadaEm;
    private LocalDateTime finalizadaEm;
    private String retiradaPor;
    private int avisosEnviados;

    protected Correspondencia() {
    }

    public Correspondencia(EmpresaDomiciliada empresa, String remetente, TipoCorrespondencia tipo, String observacao,
                           String codigoRetirada, LocalDateTime recebidaEm) {
        if (remetente == null || remetente.isBlank()) {
            throw new DadosInvalidosException("Informe o remetente da correspondência.");
        }
        this.empresaId = empresa.getId();
        this.empresaNome = empresa.getRazaoSocial();
        this.remetente = remetente.trim();
        this.tipo = tipo == null ? TipoCorrespondencia.COMUM : tipo;
        this.observacao = observacao == null ? "" : observacao.trim();
        this.codigoRetirada = codigoRetirada;
        this.recebidaEm = recebidaEm;
    }

    public void registrarAviso(LocalDateTime agora) {
        if (avisadaEm == null) {
            avisadaEm = agora;
        }
        avisosEnviados++;
    }

    public void confirmar(LocalDateTime agora) {
        if (status == StatusCorrespondencia.AVISADA) {
            status = StatusCorrespondencia.CONFIRMADA;
            confirmadaEm = agora;
        }
    }

    public void retirar(String codigoInformado, String quem, LocalDateTime agora) {
        if (!status.isPendente()) {
            throw new DadosInvalidosException("Esta correspondência já foi " + status.getDescricao().toLowerCase() + ".");
        }
        if (codigoInformado == null || !codigoInformado.trim().equals(codigoRetirada)) {
            throw new DadosInvalidosException("Código de retirada incorreto. Ele foi enviado no WhatsApp da empresa.");
        }
        if (quem == null || quem.isBlank()) {
            throw new DadosInvalidosException("Informe o nome de quem está retirando.");
        }
        status = StatusCorrespondencia.RETIRADA;
        retiradaPor = quem.trim();
        finalizadaEm = agora;
    }

    public void digitalizar(LocalDateTime agora) {
        if (!status.isPendente()) {
            throw new DadosInvalidosException("Esta correspondência já foi " + status.getDescricao().toLowerCase() + ".");
        }
        status = StatusCorrespondencia.DIGITALIZADA;
        finalizadaEm = agora;
    }

    /** Urgente e ainda sem confirmação da empresa: precisa de atenção da recepção. */
    public boolean isUrgenteSemConfirmacao() {
        return tipo.isUrgente() && status == StatusCorrespondencia.AVISADA;
    }

    public Duration getTempoNaRecepcao(LocalDateTime agora) {
        LocalDateTime fim = finalizadaEm == null ? agora : finalizadaEm;
        return Duration.between(recebidaEm, fim);
    }

    public String getEmpresaId() {
        return empresaId;
    }

    public String getEmpresaNome() {
        return empresaNome;
    }

    public String getRemetente() {
        return remetente;
    }

    public TipoCorrespondencia getTipo() {
        return tipo;
    }

    public String getObservacao() {
        return observacao;
    }

    public StatusCorrespondencia getStatus() {
        return status;
    }

    public String getCodigoRetirada() {
        return codigoRetirada;
    }

    public LocalDateTime getRecebidaEm() {
        return recebidaEm;
    }

    public LocalDateTime getAvisadaEm() {
        return avisadaEm;
    }

    public LocalDateTime getConfirmadaEm() {
        return confirmadaEm;
    }

    public LocalDateTime getFinalizadaEm() {
        return finalizadaEm;
    }

    public String getRetiradaPor() {
        return retiradaPor;
    }

    public int getAvisosEnviados() {
        return avisosEnviados;
    }
}
