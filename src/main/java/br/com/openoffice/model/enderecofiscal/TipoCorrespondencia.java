package br.com.openoffice.model.enderecofiscal;

/** Classificação da correspondência recebida, que define a urgência do aviso. */
public enum TipoCorrespondencia {
    COMUM("Comum", "selo-neutro", false),
    REGISTRADA("Registrada / AR", "selo-info", false),
    JUDICIAL_FISCAL("Judicial ou fiscal", "selo-erro", true);

    private final String descricao;
    private final String classeSelo;
    private final boolean urgente;

    TipoCorrespondencia(String descricao, String classeSelo, boolean urgente) {
        this.descricao = descricao;
        this.classeSelo = classeSelo;
        this.urgente = urgente;
    }

    public String getDescricao() {
        return descricao;
    }

    public String getClasseSelo() {
        return classeSelo;
    }

    public boolean isUrgente() {
        return urgente;
    }
}
