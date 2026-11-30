package br.com.openoffice.web.controller;

import br.com.openoffice.config.EspacoConfig;
import br.com.openoffice.enums.Perfil;
import br.com.openoffice.exception.RegraNegocioException;
import br.com.openoffice.model.espaco.Espaco;
import br.com.openoffice.model.financeiro.Orcamento;
import br.com.openoffice.model.pessoa.Membro;
import br.com.openoffice.model.pessoa.Usuario;
import br.com.openoffice.regra.RegrasCoworking;
import br.com.openoffice.service.EspacoService;
import br.com.openoffice.service.MidiaService;
import br.com.openoffice.service.ReservaService;
import br.com.openoffice.service.dto.AgendaDia;
import br.com.openoffice.service.dto.SolicitacaoReserva;
import br.com.openoffice.util.Formatador;
import br.com.openoffice.web.form.ReservaForm;
import br.com.openoffice.web.seguranca.Sessao;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpSession;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.Serializable;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Site público de reservas: qualquer pessoa vê as salas (planta 3D, fotos, vídeos e horários livres)
 * e escolhe o horário sem login. O cadastro ou o login só são pedidos na hora de confirmar e pagar.
 */
@Controller
public class ReservaPublicaController {

    static final String PENDENTE = "reservaPendente";

    /** Escolha guardada na sessão enquanto a pessoa entra ou cria a conta. */
    public record ReservaPendente(String espacoId, LocalDate data, int inicio, int fim, int participantes)
            implements Serializable {
    }

    private final EspacoService espacos;
    private final ReservaService reservas;
    private final Sessao sessao;
    private final EspacoConfig espaco;
    private final Clock relogio;
    private final ObjectMapper json = new ObjectMapper();

    public ReservaPublicaController(EspacoService espacos, ReservaService reservas, Sessao sessao,
                                    EspacoConfig espaco, Clock relogio) {
        this.espacos = espacos;
        this.reservas = reservas;
        this.sessao = sessao;
        this.espaco = espaco;
        this.relogio = relogio;
    }

    private LocalDate hoje() {
        return LocalDate.now(relogio);
    }

    /** Datas aceitas no site: de hoje até 30 dias à frente. */
    private LocalDate dataValida(LocalDate data) {
        LocalDate hoje = hoje();
        if (data == null || data.isBefore(hoje) || data.isAfter(hoje.plusDays(30))) {
            return hoje;
        }
        return data;
    }

    private List<LocalDate> proximosDias() {
        List<LocalDate> dias = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            dias.add(hoje().plusDays(i));
        }
        return dias;
    }

    public static String precoTexto(Espaco e) {
        return e.getPrecoHora().signum() == 0 ? "Incluída nos planos" : Formatador.moeda(e.getPrecoHora()) + "/hora";
    }

    public static String regraTexto(Espaco e) {
        if (e.isExclusivoVip()) {
            return "Exclusiva para assinantes do plano VIP";
        }
        if (e.permiteAvulso()) {
            return "Reserva avulsa: pague só pelas horas que usar";
        }
        return "Para quem tem plano de coworking";
    }

    private List<Integer> horasLivres(AgendaDia.Linha linha, LocalDate dia) {
        LocalDateTime agora = LocalDateTime.now(relogio);
        return linha.celulas().stream()
                .filter(AgendaDia.Celula::isLivre)
                .map(AgendaDia.Celula::hora)
                .filter(h -> !dia.equals(agora.toLocalDate()) || h > agora.getHour())
                .toList();
    }

    @GetMapping("/reservar")
    public String vitrine(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data,
                          Model model) throws Exception {
        LocalDate dia = dataValida(data);
        AgendaDia agenda = reservas.agenda(dia, null);
        LocalDateTime agora = LocalDateTime.now(relogio);
        List<Map<String, Object>> dados = new ArrayList<>();
        List<Map<String, Object>> cartoes = new ArrayList<>();
        for (AgendaDia.Linha linha : agenda.linhas()) {
            Espaco e = linha.espaco();
            List<Integer> livres = horasLivres(linha, dia);
            boolean ocupadoAgora = dia.equals(agora.toLocalDate()) && linha.celulas().stream()
                    .anyMatch(c -> c.hora() == agora.getHour() && !c.isLivre());
            Map<String, Object> d = new LinkedHashMap<>();
            d.put("id", e.getId());
            d.put("nome", e.getNome());
            d.put("tipo", e.getTipo().name());
            d.put("tipoDescricao", e.getTipo().getDescricao());
            d.put("capacidade", e.getCapacidade());
            d.put("descricao", e.getDescricao() == null ? "" : e.getDescricao());
            d.put("preco", precoTexto(e));
            d.put("regra", regraTexto(e));
            d.put("vip", e.isExclusivoVip());
            d.put("avulsa", e.permiteAvulso());
            d.put("livres", livres);
            d.put("ocupadoAgora", ocupadoAgora);
            d.put("midias", e.getMidias().stream().map(m -> Map.of("url", MidiaService.url(e.getId(), m),
                    "video", Espaco.isVideo(m))).toList());
            dados.add(d);
            cartoes.add(d);
        }
        // "</" quebraria a tag <script> onde o JSON é embutido.
        model.addAttribute("dadosJson", json.writeValueAsString(dados).replace("</", "<\\/"));
        model.addAttribute("espacos", cartoes);
        model.addAttribute("data", dia);
        model.addAttribute("dias", proximosDias());
        model.addAttribute("espaco", espaco);
        return "publico/reservar";
    }

    @GetMapping("/reservar/sala/{id}")
    public String sala(@PathVariable String id,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data,
                       @RequestParam(required = false) Integer hora, Model model) {
        Espaco e = espacos.buscarAtivo(id);
        LocalDate dia = dataValida(data);
        AgendaDia.Linha linha = reservas.agenda(dia, null).linhas().stream()
                .filter(l -> l.espaco().getId().equals(id)).findFirst().orElse(null);
        List<Integer> livres = linha == null ? List.of() : horasLivres(linha, dia);
        List<Map<String, Object>> horas = new ArrayList<>();
        for (int h = RegrasCoworking.ABERTURA.getHour(); h < RegrasCoworking.FECHAMENTO.getHour(); h++) {
            horas.add(Map.of("hora", h, "livre", livres.contains(h)));
        }
        model.addAttribute("sala", e);
        model.addAttribute("preco", precoTexto(e));
        model.addAttribute("regra", regraTexto(e));
        model.addAttribute("midias", e.getMidias().stream().map(m -> Map.of("url", MidiaService.url(id, m),
                "video", Espaco.isVideo(m))).toList());
        model.addAttribute("horas", horas);
        model.addAttribute("livres", livres);
        model.addAttribute("horaInicial", hora != null && livres.contains(hora) ? hora : null);
        model.addAttribute("data", dia);
        model.addAttribute("dias", proximosDias());
        model.addAttribute("espaco", espaco);
        return "publico/sala";
    }

    @PostMapping("/reservar/sala/{id}")
    public String escolher(@PathVariable String id,
                           @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data,
                           @RequestParam int inicio, @RequestParam(defaultValue = "1") int duracao,
                           @RequestParam(defaultValue = "1") int participantes, HttpSession session,
                           RedirectAttributes redirect) {
        Espaco e = espacos.buscarAtivo(id);
        int fim = inicio + Math.max(1, Math.min(duracao, 8));
        if (inicio < RegrasCoworking.ABERTURA.getHour() || fim > RegrasCoworking.FECHAMENTO.getHour()) {
            redirect.addFlashAttribute("erro", "Escolha um horário entre " + RegrasCoworking.ABERTURA.getHour()
                    + "h e " + RegrasCoworking.FECHAMENTO.getHour() + "h.");
            return "redirect:/reservar/sala/" + id + "?data=" + data;
        }
        int pessoas = Math.max(1, Math.min(participantes, e.getCapacidade()));
        session.setAttribute(PENDENTE, new ReservaPendente(id, dataValida(data), inicio, fim, pessoas));
        return "redirect:/reservar/confirmar";
    }

    @GetMapping("/reservar/confirmar")
    public String confirmar(HttpSession session, Model model) {
        ReservaPendente p = (ReservaPendente) session.getAttribute(PENDENTE);
        if (p == null) {
            return "redirect:/reservar";
        }
        Espaco e = espacos.buscarAtivo(p.espacoId());
        SolicitacaoReserva pedido = new SolicitacaoReserva(p.espacoId(), p.data(), LocalTime.of(p.inicio(), 0),
                LocalTime.of(p.fim(), 0), p.participantes());
        Optional<Usuario> usuario = sessao.usuario(session);
        model.addAttribute("pendente", p);
        model.addAttribute("sala", e);
        model.addAttribute("preco", precoTexto(e));
        model.addAttribute("regra", regraTexto(e));
        model.addAttribute("espaco", espaco);
        model.addAttribute("estimativa", e.calcularValor(Duration.ofHours(p.fim() - p.inicio()), false));
        if (usuario.isPresent() && usuario.get().getPerfil() == Perfil.MEMBRO) {
            Membro membro = (Membro) usuario.get();
            try {
                Orcamento orcamento = reservas.simular(membro, pedido);
                ReservaForm form = new ReservaForm();
                form.setEspacoId(p.espacoId());
                form.setData(p.data());
                form.setInicio(pedido.inicio());
                form.setFim(pedido.fim());
                form.setParticipantes(p.participantes());
                model.addAttribute("form", form);
                model.addAttribute("orcamento", orcamento);
                model.addAttribute("espaco", e);
                return "membro/reserva-resumo";
            } catch (RegraNegocioException ex) {
                model.addAttribute("erro", ex.getMessage());
            }
        } else if (usuario.isPresent()) {
            model.addAttribute("erro", "Você está conectado como administrador. Para reservar, entre com uma conta de cliente.");
        }
        return "publico/confirmar";
    }
}
