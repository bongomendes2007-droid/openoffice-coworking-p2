package br.com.openoffice.model.mensagem;

import java.time.LocalDateTime;

/** Uma mensagem dentro de uma conversa (entrada do cliente ou saída do coworking). */
public class Mensagem {

    private AutorMensagem autor;
    private String texto;
    private LocalDateTime enviadaEm;

    protected Mensagem() {
    }

    public Mensagem(AutorMensagem autor, String texto, LocalDateTime enviadaEm) {
        this.autor = autor;
        this.texto = texto;
        this.enviadaEm = enviadaEm;
    }

    public AutorMensagem getAutor() {
        return autor;
    }

    public String getTexto() {
        return texto;
    }

    public LocalDateTime getEnviadaEm() {
        return enviadaEm;
    }
}
