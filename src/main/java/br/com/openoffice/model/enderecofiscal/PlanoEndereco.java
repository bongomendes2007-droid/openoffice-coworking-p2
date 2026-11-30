package br.com.openoffice.model.enderecofiscal;

/** Tipos de contrato de endereço oferecidos pelo coworking. O preço vem da configuração do espaço. */
public enum PlanoEndereco {
    COMERCIAL("Endereço comercial"),
    FISCAL("Endereço fiscal"),
    FLEXIVEL("Escritório flexível (endereço fiscal + coworking)");

    private final String descricao;

    PlanoEndereco(String descricao) {
        this.descricao = descricao;
    }

    public String getDescricao() {
        return descricao;
    }
}
