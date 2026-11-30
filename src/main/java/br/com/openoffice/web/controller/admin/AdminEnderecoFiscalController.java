package br.com.openoffice.web.controller.admin;

import br.com.openoffice.model.enderecofiscal.Correspondencia;
import br.com.openoffice.model.enderecofiscal.EmpresaDomiciliada;
import br.com.openoffice.model.enderecofiscal.PlanoEndereco;
import br.com.openoffice.model.enderecofiscal.TipoCorrespondencia;
import br.com.openoffice.service.EnderecoFiscalService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Endereço fiscal: empresas domiciliadas, cobrança e correspondências da recepção. */
@Controller
@RequestMapping("/admin/endereco-fiscal")
public class AdminEnderecoFiscalController {

    private final EnderecoFiscalService servico;

    public AdminEnderecoFiscalController(EnderecoFiscalService servico) {
        this.servico = servico;
    }

    @GetMapping
    public String empresas(Model model) {
        List<EmpresaDomiciliada> empresas = servico.listar();
        Map<String, Long> pendentesPorEmpresa = new HashMap<>();
        for (Correspondencia c : servico.pendentes()) {
            pendentesPorEmpresa.merge(c.getEmpresaId(), 1L, Long::sum);
        }
        model.addAttribute("resumo", servico.resumo());
        model.addAttribute("empresas", empresas);
        model.addAttribute("pendentesPorEmpresa", pendentesPorEmpresa);
        model.addAttribute("planos", PlanoEndereco.values());
        model.addAttribute("precos", Map.of(
                PlanoEndereco.COMERCIAL, servico.precoDo(PlanoEndereco.COMERCIAL),
                PlanoEndereco.FISCAL, servico.precoDo(PlanoEndereco.FISCAL),
                PlanoEndereco.FLEXIVEL, servico.precoDo(PlanoEndereco.FLEXIVEL)));
        return "admin/endereco-fiscal";
    }

    @PostMapping("/empresas")
    public String cadastrar(@RequestParam String razaoSocial, @RequestParam String cnpj,
                            @RequestParam String responsavel, @RequestParam String whatsapp,
                            @RequestParam(required = false) String email, @RequestParam PlanoEndereco plano,
                            @RequestParam(defaultValue = "10") int diaVencimento, RedirectAttributes redirect) {
        EmpresaDomiciliada e = servico.cadastrar(razaoSocial, cnpj, responsavel, whatsapp, email, plano, diaVencimento);
        redirect.addFlashAttribute("sucesso", e.getRazaoSocial() + " cadastrada. A mensagem de boas-vindas foi "
                + "enviada no WhatsApp de " + e.getResponsavel() + ".");
        return "redirect:/admin/endereco-fiscal";
    }

    @GetMapping("/empresas/{id}")
    public String empresa(@PathVariable String id, Model model) {
        model.addAttribute("empresa", servico.buscar(id));
        model.addAttribute("correspondencias", servico.daEmpresa(id));
        return "admin/empresa-domiciliada";
    }

    @PostMapping("/empresas/{id}/pagamento")
    public String pagamento(@PathVariable String id, RedirectAttributes redirect) {
        servico.registrarPagamento(id);
        redirect.addFlashAttribute("sucesso", "Pagamento registrado e confirmação enviada no WhatsApp.");
        return "redirect:/admin/endereco-fiscal";
    }

    @PostMapping("/empresas/{id}/cobrar")
    public String cobrar(@PathVariable String id, RedirectAttributes redirect) {
        servico.enviarLembreteCobranca(id);
        redirect.addFlashAttribute("sucesso", "Lembrete de cobrança enviado no WhatsApp.");
        return "redirect:/admin/endereco-fiscal";
    }

    @PostMapping("/empresas/{id}/desligamento")
    public String desligamento(@PathVariable String id, RedirectAttributes redirect) {
        servico.iniciarDesligamento(id);
        redirect.addFlashAttribute("sucesso", "Desligamento iniciado. A empresa recebeu o comunicado com o prazo de "
                + EnderecoFiscalService.PRAZO_DESLIGAMENTO_DIAS + " dias para trocar o endereço do CNPJ.");
        return "redirect:/admin/endereco-fiscal";
    }

    @GetMapping("/correspondencias")
    public String correspondencias(Model model) {
        model.addAttribute("resumo", servico.resumo());
        model.addAttribute("empresas", servico.noEndereco());
        model.addAttribute("tipos", TipoCorrespondencia.values());
        model.addAttribute("pendentes", servico.pendentes());
        model.addAttribute("historico", servico.historico(50));
        return "admin/correspondencias";
    }

    @PostMapping("/correspondencias")
    public String registrar(@RequestParam String empresaId, @RequestParam String remetente,
                            @RequestParam TipoCorrespondencia tipo, @RequestParam(required = false) String observacao,
                            RedirectAttributes redirect) {
        Correspondencia c = servico.registrarCorrespondencia(empresaId, remetente, tipo, observacao);
        redirect.addFlashAttribute("sucesso", "Correspondência registrada e aviso enviado no WhatsApp da "
                + c.getEmpresaNome() + ". Código de retirada: " + c.getCodigoRetirada() + ".");
        return "redirect:/admin/endereco-fiscal/correspondencias";
    }

    @PostMapping("/correspondencias/{id}/retirada")
    public String retirada(@PathVariable String id, @RequestParam String codigo, @RequestParam String quem,
                           RedirectAttributes redirect) {
        Correspondencia c = servico.registrarRetirada(id, codigo, quem);
        redirect.addFlashAttribute("sucesso", "Retirada registrada para " + c.getRetiradaPor() + ".");
        return "redirect:/admin/endereco-fiscal/correspondencias";
    }

    @PostMapping("/correspondencias/{id}/digitalizar")
    public String digitalizar(@PathVariable String id, RedirectAttributes redirect) {
        servico.digitalizar(id);
        redirect.addFlashAttribute("sucesso", "Correspondência marcada como digitalizada. A empresa foi avisada.");
        return "redirect:/admin/endereco-fiscal/correspondencias";
    }

    @PostMapping("/correspondencias/{id}/reavisar")
    public String reavisar(@PathVariable String id, RedirectAttributes redirect) {
        servico.reenviarAviso(id);
        redirect.addFlashAttribute("sucesso", "Aviso reenviado no WhatsApp.");
        return "redirect:/admin/endereco-fiscal/correspondencias";
    }
}
