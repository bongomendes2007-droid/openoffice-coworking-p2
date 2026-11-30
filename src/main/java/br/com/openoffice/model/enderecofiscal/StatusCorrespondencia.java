package br.com.openoffice.model.enderecofiscal;

/** Caminho da correspondência: chegou, a empresa foi avisada, confirmou a leitura e retirou. */
public enum StatusCorrespondencia {
    AVISADA("Avisada", "selo-alerta"),
    CONFIRMADA("Aviso confirmado", "selo-info"),
    RETIRADA("Retirada", "selo-ok"),
    DIGITALIZADA("Digitalizada", "selo-ok");

    private final String descricao;
    private final String classeSelo;

    StatusCorrespondencia(String descricao, String classeSelo) {
        this.descricao = descricao;
        this.classeSelo = classeSelo;
    }

    public String getDescricao() {
        return descricao;
    }

    public String getClasseSelo() {
        return classeSelo;
    }

    /** Ainda está na recepção esperando a empresa. */
    public boolean isPendente() {
        return this == AVISADA || this == CONFIRMADA;
    }
}
