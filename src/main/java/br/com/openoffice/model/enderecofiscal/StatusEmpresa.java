package br.com.openoffice.model.enderecofiscal;

/** Situação da empresa que usa o endereço do coworking. */
public enum StatusEmpresa {
    ATIVA("Ativa", "selo-ok"),
    INADIMPLENTE("Inadimplente", "selo-erro"),
    EM_DESLIGAMENTO("Em desligamento", "selo-alerta"),
    ENCERRADA("Encerrada", "selo-neutro");

    private final String descricao;
    private final String classeSelo;

    StatusEmpresa(String descricao, String classeSelo) {
        this.descricao = descricao;
        this.classeSelo = classeSelo;
    }

    public String getDescricao() {
        return descricao;
    }

    public String getClasseSelo() {
        return classeSelo;
    }

    /** Empresas que ainda estão registradas no endereço (recebem correspondência). */
    public boolean isNoEndereco() {
        return this != ENCERRADA;
    }
}
