package br.com.openoffice.model.mensagem;

/** Quem escreveu cada mensagem da conversa. */
public enum AutorMensagem {
    CLIENTE("Cliente"),
    IA("Atendente IA"),
    EQUIPE("Equipe"),
    SISTEMA("Aviso automático");

    private final String descricao;

    AutorMensagem(String descricao) {
        this.descricao = descricao;
    }

    public String getDescricao() {
        return descricao;
    }

    /** Mensagens que saem do coworking para o cliente. */
    public boolean isSaida() {
        return this != CLIENTE;
    }
}
