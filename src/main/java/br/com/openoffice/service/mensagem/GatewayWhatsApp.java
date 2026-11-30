package br.com.openoffice.service.mensagem;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * Envio de mensagens pela API oficial do WhatsApp (WhatsApp Cloud API, da Meta).
 *
 * Sem token configurado o sistema fica em modo demonstração: as mensagens aparecem na central
 * e no simulador, mas não saem para um celular de verdade. Para ligar, preencha no .env:
 * WHATSAPP_TOKEN e WHATSAPP_PHONE_NUMBER_ID (dados da conta do coworking no Meta Business).
 *
 * Regra da Meta: fora da janela de 24h desde a última mensagem do cliente, só é possível enviar
 * modelos aprovados. Os avisos automáticos (correspondência, reserva) devem virar modelos de
 * "utilidade" na implantação.
 */
@Component
public class GatewayWhatsApp {

    private static final Logger log = LoggerFactory.getLogger(GatewayWhatsApp.class);

    private final String token;
    private final String phoneNumberId;
    private final String versaoApi;
    private final ObjectMapper json = new ObjectMapper();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    public GatewayWhatsApp(@Value("${whatsapp.token:}") String token,
                           @Value("${whatsapp.phone-number-id:}") String phoneNumberId,
                           @Value("${whatsapp.api-versao:v21.0}") String versaoApi) {
        this.token = token == null ? "" : token.trim();
        this.phoneNumberId = phoneNumberId == null ? "" : phoneNumberId.trim();
        this.versaoApi = versaoApi;
    }

    public boolean isConectado() {
        return !token.isEmpty() && !phoneNumberId.isEmpty();
    }

    /** Envia um texto. Nunca lança exceção: uma falha de envio não pode derrubar a tela da recepção. */
    public boolean enviarTexto(String telefoneSoDigitos, String texto) {
        if (!isConectado()) {
            log.debug("WhatsApp em modo demonstração. Mensagem para {} registrada só no sistema.", telefoneSoDigitos);
            return false;
        }
        try {
            String destino = telefoneSoDigitos.startsWith("55") ? telefoneSoDigitos : "55" + telefoneSoDigitos;
            ObjectNode corpo = json.createObjectNode();
            corpo.put("messaging_product", "whatsapp");
            corpo.put("to", destino);
            corpo.put("type", "text");
            corpo.putObject("text").put("body", texto);
            HttpRequest req = HttpRequest.newBuilder(
                            URI.create("https://graph.facebook.com/" + versaoApi + "/" + phoneNumberId + "/messages"))
                    .timeout(Duration.ofSeconds(15))
                    .header("Authorization", "Bearer " + token)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(corpo)))
                    .build();
            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() >= 300) {
                log.warn("WhatsApp recusou o envio para {} (HTTP {}): {}", destino, resp.statusCode(), resp.body());
                return false;
            }
            return true;
        } catch (Exception e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            log.warn("Falha ao enviar mensagem pelo WhatsApp: {}", e.getMessage());
            return false;
        }
    }
}
