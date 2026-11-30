package br.com.openoffice.web.controller;

import br.com.openoffice.model.espaco.Espaco;
import br.com.openoffice.service.EspacoService;
import br.com.openoffice.service.MidiaService;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.MediaTypeFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.nio.file.Path;
import java.time.Duration;

/** Fotos e vídeos dos espaços: envio pelo administrador e exibição no site de reservas. */
@Controller
public class MidiaController {

    private final MidiaService midias;
    private final EspacoService espacos;

    public MidiaController(MidiaService midias, EspacoService espacos) {
        this.midias = midias;
        this.espacos = espacos;
    }

    @GetMapping("/midia/{espacoId}/{arquivo}")
    public ResponseEntity<Resource> arquivo(@PathVariable String espacoId, @PathVariable String arquivo) {
        Path caminho = midias.arquivo(espacoId, arquivo).orElse(null);
        if (caminho == null) {
            return ResponseEntity.notFound().build();
        }
        MediaType tipo = MediaTypeFactory.getMediaType(arquivo).orElse(MediaType.APPLICATION_OCTET_STREAM);
        return ResponseEntity.ok()
                .contentType(tipo)
                .cacheControl(CacheControl.maxAge(Duration.ofDays(7)))
                .body(new FileSystemResource(caminho));
    }

    @GetMapping("/admin/espacos/{id}/midias")
    public String galeria(@PathVariable String id, Model model) {
        Espaco e = espacos.buscar(id);
        model.addAttribute("espaco", e);
        return "admin/espaco-midias";
    }

    @PostMapping("/admin/espacos/{id}/midias")
    public String enviar(@PathVariable String id, @RequestParam("arquivos") MultipartFile[] arquivos,
                         RedirectAttributes redirect) {
        int enviados = 0;
        for (MultipartFile a : arquivos) {
            if (a != null && !a.isEmpty()) {
                midias.salvar(id, a);
                enviados++;
            }
        }
        redirect.addFlashAttribute(enviados > 0 ? "sucesso" : "erro", enviados > 0
                ? enviados + (enviados == 1 ? " arquivo enviado." : " arquivos enviados.") + " Já aparecem no site de reservas."
                : "Escolha pelo menos uma foto ou um vídeo.");
        return "redirect:/admin/espacos/" + id + "/midias";
    }

    @PostMapping("/admin/espacos/{id}/midias/remover")
    public String remover(@PathVariable String id, @RequestParam String arquivo, RedirectAttributes redirect) {
        midias.remover(id, arquivo);
        redirect.addFlashAttribute("sucesso", "Arquivo removido da galeria.");
        return "redirect:/admin/espacos/" + id + "/midias";
    }
}
