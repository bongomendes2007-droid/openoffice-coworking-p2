package br.com.openoffice.model.mensagem;

/** Quem é a pessoa do outro lado da conversa. */
public enum OrigemContato {
    LEAD("Novo contato", "selo-alerta"),
    MEMBRO("Membro", "selo-info"),
    EMPRESA("Endereço fiscal", "selo-vip");

    private final String descricao;
    private final String classeSelo;

    OrigemContato(String descricao, String classeSelo) {
        this.descricao = descricao;
        this.classeSelo = classeSelo;
    }

    public String getDescricao() {
        return descricao;
    }

    public String getClasseSelo() {
        return classeSelo;
    }
}
