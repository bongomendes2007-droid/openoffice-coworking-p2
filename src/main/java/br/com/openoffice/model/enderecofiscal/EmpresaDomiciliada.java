package br.com.openoffice.model.enderecofiscal;

import br.com.openoffice.exception.DadosInvalidosException;
import br.com.openoffice.model.Entidade;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Empresa que registrou o CNPJ no endereço do coworking. */
public class EmpresaDomiciliada extends Entidade {

    private String razaoSocial;
    private String cnpj;
    private String responsavel;
    private String whatsapp;
    private String email;
    private PlanoEndereco plano;
    private BigDecimal mensalidade;
    private int diaVencimento;
    private LocalDate inicio;
    private StatusEmpresa status = StatusEmpresa.ATIVA;
    private LocalDate pagoAte;
    private LocalDateTime atualizadaEm;

    protected EmpresaDomiciliada() {
    }

    public EmpresaDomiciliada(String razaoSocial, String cnpj, String responsavel, String whatsapp, String email,
                              PlanoEndereco plano, BigDecimal mensalidade, int diaVencimento, LocalDate inicio) {
        if (razaoSocial == null || razaoSocial.isBlank()) {
            throw new DadosInvalidosException("Informe a razão social da empresa.");
        }
        if (responsavel == null || responsavel.isBlank()) {
            throw new DadosInvalidosException("Informe o nome do responsável.");
        }
        if (whatsapp == null || whatsapp.replaceAll("\\D", "").length() < 10) {
            throw new DadosInvalidosException("Informe o WhatsApp do responsável com DDD.");
        }
        if (diaVencimento < 1 || diaVencimento > 28) {
            throw new DadosInvalidosException("O dia de vencimento deve ficar entre 1 e 28.");
        }
        this.razaoSocial = razaoSocial.trim();
        this.cnpj = formatarCnpj(cnpj);
        this.responsavel = responsavel.trim();
        this.whatsapp = whatsapp.trim();
        this.email = email == null ? "" : email.trim();
        this.plano = plano == null ? PlanoEndereco.FISCAL : plano;
        this.mensalidade = mensalidade;
        this.diaVencimento = diaVencimento;
        this.inicio = inicio;
        this.pagoAte = inicio.plusMonths(1);
    }

    /** Aceita o CNPJ com ou sem pontuação e devolve no formato 00.000.000/0000-00. */
    static String formatarCnpj(String cnpj) {
        String d = cnpj == null ? "" : cnpj.replaceAll("\\D", "");
        if (d.length() != 14) {
            throw new DadosInvalidosException("CNPJ inválido: informe os 14 números.");
        }
        return d.substring(0, 2) + "." + d.substring(2, 5) + "." + d.substring(5, 8) + "/" + d.substring(8, 12)
                + "-" + d.substring(12);
    }

    public void registrarPagamento(LocalDateTime agora) {
        LocalDate base = pagoAte == null || pagoAte.isBefore(agora.toLocalDate()) ? agora.toLocalDate() : pagoAte;
        pagoAte = base.plusMonths(1);
        if (status == StatusEmpresa.INADIMPLENTE) {
            status = StatusEmpresa.ATIVA;
        }
        atualizadaEm = agora;
    }

    public void marcarInadimplente(LocalDateTime agora) {
        if (status == StatusEmpresa.ATIVA) {
            status = StatusEmpresa.INADIMPLENTE;
            atualizadaEm = agora;
        }
    }

    public void iniciarDesligamento(LocalDateTime agora) {
        status = StatusEmpresa.EM_DESLIGAMENTO;
        atualizadaEm = agora;
    }

    public void encerrar(LocalDateTime agora) {
        status = StatusEmpresa.ENCERRADA;
        atualizadaEm = agora;
    }

    public long diasEmAtraso(LocalDate hoje) {
        if (pagoAte == null || !pagoAte.isBefore(hoje)) {
            return 0;
        }
        return java.time.temporal.ChronoUnit.DAYS.between(pagoAte, hoje);
    }

    public String getRazaoSocial() {
        return razaoSocial;
    }

    public String getCnpj() {
        return cnpj;
    }

    public String getResponsavel() {
        return responsavel;
    }

    public String getWhatsapp() {
        return whatsapp;
    }

    public String getEmail() {
        return email;
    }

    public PlanoEndereco getPlano() {
        return plano;
    }

    public BigDecimal getMensalidade() {
        return mensalidade;
    }

    public int getDiaVencimento() {
        return diaVencimento;
    }

    public LocalDate getInicio() {
        return inicio;
    }

    public StatusEmpresa getStatus() {
        return status;
    }

    public LocalDate getPagoAte() {
        return pagoAte;
    }

    public LocalDateTime getAtualizadaEm() {
        return atualizadaEm;
    }
}
