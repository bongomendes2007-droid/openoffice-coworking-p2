package br.com.openoffice.web.controller.admin;

import br.com.openoffice.model.mensagem.Conversa;
import br.com.openoffice.service.mensagem.CentralMensagensService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.List;
import java.util.Map;

/** Central de mensagens da recepção: todas as conversas de WhatsApp num só lugar. */
@Controller
@RequestMapping("/admin/mensagens")
public class AdminMensagensController {

    private final CentralMensagensService central;

    public AdminMensagensController(CentralMensagensService central) {
        this.central = central;
    }

    @GetMapping
    public String caixa(@RequestParam(required = false) String c, @RequestParam(defaultValue = "todas") String filtro,
                        Model model) {
        List<Conversa> lista = central.recentes();
        lista = switch (filtro) {
            case "atencao" -> lista.stream().filter(x -> x.getPrecisaAtencao() != null).toList();
            case "nao-lidas" -> lista.stream().filter(x -> x.getNaoLidas() > 0).toList();
            case "leads" -> lista.stream().filter(x -> x.getOrigem().name().equals("LEAD")).toList();
            case "empresas" -> lista.stream().filter(x -> x.getOrigem().name().equals("EMPRESA")).toList();
            default -> lista;
        };
        Conversa aberta = null;
        if (c != null && !c.isBlank()) {
            central.marcarComoLida(c);
            aberta = central.buscar(c);
        }
        model.addAttribute("conversas", lista);
        model.addAttribute("aberta", aberta);
        model.addAttribute("filtro", filtro);
        model.addAttribute("versao", central.versao());
        model.addAttribute("iaConectada", central.isIaConectada());
        model.addAttribute("whatsappConectado", central.isWhatsappConectado());
        model.addAttribute("digitando", aberta != null && central.isDigitando(aberta.getId()));
        model.addAttribute("totalAtencao", central.precisandoAtencao());
        return "admin/mensagens";
    }

    @PostMapping("/{id}/responder")
    public String responder(@PathVariable String id, @RequestParam String texto,
                            @RequestParam(defaultValue = "todas") String filtro) {
        central.responderPelaEquipe(id, texto);
        return "redirect:/admin/mensagens?c=" + id + "&filtro=" + filtro;
    }

    @PostMapping("/{id}/ia")
    public String alternarIa(@PathVariable String id, @RequestParam boolean ativar,
                             @RequestParam(defaultValue = "todas") String filtro) {
        if (ativar) {
            central.devolverParaIa(id);
        } else {
            central.pausarIa(id);
        }
        return "redirect:/admin/mensagens?c=" + id + "&filtro=" + filtro;
    }

    @PostMapping("/{id}/resolver")
    public String resolver(@PathVariable String id, @RequestParam(defaultValue = "todas") String filtro) {
        central.resolverAtencao(id);
        return "redirect:/admin/mensagens?c=" + id + "&filtro=" + filtro;
    }

    /** A tela consulta este número a cada poucos segundos e se recarrega quando chega mensagem nova. */
    @GetMapping("/versao")
    @ResponseBody
    public Map<String, Object> versao() {
        return Map.of("versao", central.versao(), "naoLidas", central.totalNaoLidas());
    }
}
