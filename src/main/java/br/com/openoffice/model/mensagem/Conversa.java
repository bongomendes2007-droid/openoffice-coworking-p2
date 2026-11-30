package br.com.openoffice.model.mensagem;

import br.com.openoffice.model.Entidade;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Conversa de WhatsApp com um contato. Junta num só lugar o que antes ficava espalhado
 * entre o celular da recepção, a planilha e o CRM: mensagens do cliente, respostas da IA,
 * respostas da equipe e avisos automáticos (reserva, correspondência, cobrança).
 */
public class Conversa extends Entidade {

    private String nome;
    private String telefone;
    private OrigemContato origem;
    /** Id do membro ou da empresa domiciliada ligada ao contato, se houver. */
    private String referenciaId;
    private boolean iaAtiva = true;
    private int naoLidas;
    /** Motivo pelo qual a conversa precisa de uma pessoa da equipe (null = não precisa). */
    private String precisaAtencao;
    private LocalDateTime atualizadaEm;
    private final List<Mensagem> mensagens = new ArrayList<>();

    protected Conversa() {
    }

    public Conversa(String nome, String telefone, OrigemContato origem, String referenciaId, LocalDateTime criadaEm) {
        this.nome = nome;
        this.telefone = normalizarTelefone(telefone);
        this.origem = origem;
        this.referenciaId = referenciaId;
        this.atualizadaEm = criadaEm;
    }

    /** Mantém só os dígitos, para encontrar o mesmo contato mesmo digitado de outro jeito. */
    public static String normalizarTelefone(String telefone) {
        return telefone == null ? "" : telefone.replaceAll("\\D", "");
    }

    public synchronized void adicionar(Mensagem mensagem) {
        mensagens.add(mensagem);
        atualizadaEm = mensagem.getEnviadaEm();
        if (mensagem.getAutor() == AutorMensagem.CLIENTE) {
            naoLidas++;
        }
    }

    public void marcarComoLida() {
        naoLidas = 0;
    }

    public void pausarIa() {
        iaAtiva = false;
    }

    public void retomarIa() {
        iaAtiva = true;
        precisaAtencao = null;
    }

    public void pedirAtencao(String motivo) {
        this.precisaAtencao = motivo;
    }

    public void resolverAtencao() {
        this.precisaAtencao = null;
    }

    public void vincular(OrigemContato origem, String referenciaId, String nome) {
        this.origem = origem;
        this.referenciaId = referenciaId;
        if (nome != null && !nome.isBlank()) {
            this.nome = nome;
        }
    }

    public synchronized Optional<Mensagem> getUltimaMensagem() {
        return mensagens.isEmpty() ? Optional.empty() : Optional.of(mensagens.get(mensagens.size() - 1));
    }

    public String getPrevia() {
        return getUltimaMensagem().map(m -> {
            String t = m.getTexto().replace('\n', ' ');
            String prefixo = m.getAutor() == AutorMensagem.CLIENTE ? "" : m.getAutor().getDescricao() + ": ";
            String completo = prefixo + t;
            return completo.length() > 70 ? completo.substring(0, 67) + "..." : completo;
        }).orElse("");
    }

    public String getIniciais() {
        String[] partes = nome == null ? new String[0] : nome.trim().split("\\s+");
        if (partes.length == 0 || partes[0].isEmpty()) {
            return "?";
        }
        String a = partes[0].substring(0, 1);
        String b = partes.length > 1 ? partes[partes.length - 1].substring(0, 1) : "";
        return (a + b).toUpperCase();
    }

    public String getNome() {
        return nome;
    }

    public String getTelefone() {
        return telefone;
    }

    public String getTelefoneFormatado() {
        String t = telefone;
        if (t.startsWith("55") && t.length() >= 12) {
            t = t.substring(2);
        }
        if (t.length() == 11) {
            return "(" + t.substring(0, 2) + ") " + t.substring(2, 7) + "-" + t.substring(7);
        }
        if (t.length() == 10) {
            return "(" + t.substring(0, 2) + ") " + t.substring(2, 6) + "-" + t.substring(6);
        }
        return telefone;
    }

    public OrigemContato getOrigem() {
        return origem;
    }

    public String getReferenciaId() {
        return referenciaId;
    }

    public boolean isIaAtiva() {
        return iaAtiva;
    }

    public int getNaoLidas() {
        return naoLidas;
    }

    public String getPrecisaAtencao() {
        return precisaAtencao;
    }

    public LocalDateTime getAtualizadaEm() {
        return atualizadaEm;
    }

    /** Cópia da lista: a tela pode ler enquanto uma resposta da IA chega em outra thread. */
    public synchronized List<Mensagem> getMensagens() {
        return List.copyOf(mensagens);
    }
}
