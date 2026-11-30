package br.com.openoffice.service.mensagem;

import br.com.openoffice.model.mensagem.AutorMensagem;
import br.com.openoffice.model.mensagem.Conversa;
import br.com.openoffice.model.mensagem.Mensagem;
import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.OutputConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Atendente com IA (Claude). Recebe a conversa, monta a "constituição" do espaço e devolve
 * a resposta. Sem chave configurada, ou se a chamada falhar, cai para o atendente por regras,
 * então o cliente nunca fica sem resposta.
 */
@Component
public class AtendenteIA {

    private static final Logger log = LoggerFactory.getLogger(AtendenteIA.class);
    /** Quantas mensagens recentes da conversa vão para a IA (memória de curto prazo). */
    private static final int HISTORICO = 30;

    private final BaseConhecimento base;
    private final AtendenteRegras regras;
    private final String modelo;
    private final AnthropicClient cliente;

    public AtendenteIA(BaseConhecimento base, AtendenteRegras regras,
                       @Value("${ia.chave:}") String chave,
                       @Value("${ia.modelo:claude-opus-5-5}") String modelo) {
        this.base = base;
        this.regras = regras;
        this.modelo = modelo;
        this.cliente = chave == null || chave.isBlank() ? null
                : AnthropicOkHttpClient.builder().apiKey(chave.trim()).build();
    }

    public boolean isIaConectada() {
        return cliente != null;
    }

    public String getModelo() {
        return modelo;
    }

    public String responder(Conversa conversa) {
        if (cliente == null) {
            return regras.responder(conversa);
        }
        try {
            MessageCreateParams.Builder params = MessageCreateParams.builder()
                    .model(modelo)
                    .maxTokens(2048L)
                    .system(base.instrucoesParaIa(conversa))
                    .outputConfig(OutputConfig.builder().effort(OutputConfig.Effort.LOW).build());
            for (Turno t : turnos(conversa.getMensagens())) {
                if (t.cliente()) {
                    params.addUserMessage(t.texto());
                } else {
                    params.addAssistantMessage(t.texto());
                }
            }
            Message resposta = cliente.messages().create(params.build());
            String texto = resposta.content().stream()
                    .flatMap(b -> b.text().stream())
                    .map(b -> b.text())
                    .collect(Collectors.joining("\n"))
                    .trim();
            return texto.isEmpty() ? regras.responder(conversa) : texto;
        } catch (RuntimeException e) {
            log.warn("IA indisponível, respondendo por regras: {}", e.getMessage());
            return regras.responder(conversa);
        }
    }

    private record Turno(boolean cliente, String texto) {
    }

    /**
     * Converte o histórico em turnos alternados (cliente / coworking), juntando mensagens seguidas
     * do mesmo lado. Avisos automáticos e respostas da equipe entram como falas do coworking.
     */
    private static List<Turno> turnos(List<Mensagem> mensagens) {
        List<Mensagem> recentes = mensagens.size() > HISTORICO
                ? mensagens.subList(mensagens.size() - HISTORICO, mensagens.size()) : mensagens;
        List<Turno> turnos = new ArrayList<>();
        for (Mensagem m : recentes) {
            boolean doCliente = m.getAutor() == AutorMensagem.CLIENTE;
            String texto = switch (m.getAutor()) {
                case SISTEMA -> "[Aviso automático enviado] " + m.getTexto();
                case EQUIPE -> "[Resposta da equipe] " + m.getTexto();
                default -> m.getTexto();
            };
            if (!turnos.isEmpty() && turnos.get(turnos.size() - 1).cliente() == doCliente) {
                Turno ultimo = turnos.remove(turnos.size() - 1);
                turnos.add(new Turno(doCliente, ultimo.texto() + "\n" + texto));
            } else {
                turnos.add(new Turno(doCliente, texto));
            }
        }
        if (!turnos.isEmpty() && !turnos.get(0).cliente()) {
            turnos.add(0, new Turno(true, "[Início da conversa]"));
        }
        return turnos;
    }
}
