package br.com.openoffice.web.controller;

import br.com.openoffice.config.EspacoConfig;
import br.com.openoffice.exception.RegraNegocioException;
import br.com.openoffice.model.mensagem.Conversa;
import br.com.openoffice.model.mensagem.Mensagem;
import br.com.openoffice.model.pessoa.Membro;
import br.com.openoffice.repository.EmpresaDomiciliadaRepository;
import br.com.openoffice.repository.UsuarioRepository;
import br.com.openoffice.service.mensagem.CentralMensagensService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Entrada do WhatsApp:
 * - /webhook/whatsapp: endereço que a Meta chama quando um cliente manda mensagem (API oficial);
 * - /whatsapp: simulador de celular para demonstrar o atendimento sem precisar da conta da Meta.
 */
@Controller
public class WhatsAppController {

    private static final Logger log = LoggerFactory.getLogger(WhatsAppController.class);
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");

    private final CentralMensagensService central;
    private final UsuarioRepository usuarios;
    private final EmpresaDomiciliadaRepository empresas;
    private final EspacoConfig espaco;
    private final String tokenVerificacao;
    private final String segredoApp;
    private final ObjectMapper json = new ObjectMapper();

    public WhatsAppController(CentralMensagensService central, UsuarioRepository usuarios,
                              EmpresaDomiciliadaRepository empresas, EspacoConfig espaco,
                              @Value("${whatsapp.verify-token:}") String tokenVerificacao,
                              @Value("${whatsapp.app-secret:}") String segredoApp) {
        this.central = central;
        this.usuarios = usuarios;
        this.empresas = empresas;
        this.espaco = espaco;
        this.tokenVerificacao = tokenVerificacao;
        this.segredoApp = segredoApp;
    }

    // ---------- Webhook da API oficial (Meta) ----------

    /** Verificação feita pela Meta ao cadastrar o webhook. */
    @GetMapping("/webhook/whatsapp")
    @ResponseBody
    public ResponseEntity<String> verificar(@RequestParam(name = "hub.mode", required = false) String modo,
                                            @RequestParam(name = "hub.verify_token", required = false) String token,
                                            @RequestParam(name = "hub.challenge", required = false) String desafio) {
        if ("subscribe".equals(modo) && !tokenVerificacao.isBlank() && tokenVerificacao.equals(token)) {
            return ResponseEntity.ok(desafio);
        }
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body("token inválido");
    }

    /** Mensagens recebidas. A assinatura é conferida quando o segredo do app está configurado. */
    @PostMapping("/webhook/whatsapp")
    @ResponseBody
    public ResponseEntity<String> receber(@RequestBody String corpo,
                                          @RequestHeader(name = "X-Hub-Signature-256", required = false) String assinatura) {
        if (!segredoApp.isBlank() && !assinaturaValida(corpo, assinatura)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("assinatura inválida");
        }
        try {
            JsonNode raiz = json.readTree(corpo);
            for (JsonNode entrada : raiz.path("entry")) {
                for (JsonNode mudanca : entrada.path("changes")) {
                    JsonNode valor = mudanca.path("value");
                    String nome = valor.path("contacts").path(0).path("profile").path("name").asText("");
                    for (JsonNode msg : valor.path("messages")) {
                        if ("text".equals(msg.path("type").asText())) {
                            central.receberDoCliente(msg.path("from").asText(), nome,
                                    msg.path("text").path("body").asText());
                        }
                    }
                }
            }
        } catch (Exception e) {
            log.warn("Webhook do WhatsApp com conteúdo inesperado: {}", e.getMessage());
        }
        return ResponseEntity.ok("ok");
    }

    private boolean assinaturaValida(String corpo, String assinatura) {
        if (assinatura == null || !assinatura.startsWith("sha256=")) {
            return false;
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(segredoApp.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String esperado = HexFormat.of().formatHex(mac.doFinal(corpo.getBytes(StandardCharsets.UTF_8)));
            return MessageDigest.isEqual(esperado.getBytes(StandardCharsets.UTF_8),
                    assinatura.substring(7).getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            return false;
        }
    }

    // ---------- Simulador (demonstração) ----------

    public record Perfil(String rotulo, String nome, String telefone, String tipo) {
    }

    @GetMapping("/whatsapp")
    public String simulador(Model model) {
        List<Perfil> perfis = new ArrayList<>();
        perfis.add(new Perfil("Novo cliente (interessado)", "Marcos Vieira", "(86) 99900-1234", "Novo contato"));
        empresas.listarTodos().stream().filter(e -> e.getStatus().isNoEndereco()).limit(3)
                .forEach(e -> perfis.add(new Perfil(e.getResponsavel() + " · " + e.getRazaoSocial(),
                        e.getResponsavel(), e.getWhatsapp(), "Endereço fiscal")));
        usuarios.listarTodos().stream().filter(Membro.class::isInstance).map(Membro.class::cast).limit(2)
                .forEach(m -> perfis.add(new Perfil(m.getNome() + " (membro)", m.getNome(), m.getTelefone(), "Membro")));
        model.addAttribute("perfis", perfis);
        model.addAttribute("nomeEspaco", espaco.getNome());
        model.addAttribute("siglaEspaco", espaco.getSigla());
        return "whatsapp";
    }

    @GetMapping("/whatsapp/api/conversa")
    @ResponseBody
    public Map<String, Object> conversa(@RequestParam String telefone) {
        Map<String, Object> r = new LinkedHashMap<>();
        List<Map<String, Object>> msgs = new ArrayList<>();
        Conversa c = central.porTelefone(telefone).orElse(null);
        if (c != null) {
            for (Mensagem m : c.getMensagens()) {
                msgs.add(Map.of("texto", m.getTexto(), "hora", m.getEnviadaEm().format(HORA),
                        "saida", m.getAutor().isSaida(), "autor", m.getAutor().getDescricao()));
            }
        }
        r.put("mensagens", msgs);
        r.put("digitando", c != null && central.isDigitando(c.getId()));
        return r;
    }

    @PostMapping("/whatsapp/api/enviar")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> enviar(@RequestParam String telefone,
                                                      @RequestParam(required = false) String nome,
                                                      @RequestParam String texto) {
        try {
            central.receberDoCliente(telefone, nome, texto);
            return ResponseEntity.ok(Map.of("ok", true));
        } catch (RegraNegocioException e) {
            return ResponseEntity.badRequest().body(Map.of("ok", false, "erro", e.getMessage()));
        }
    }
}
