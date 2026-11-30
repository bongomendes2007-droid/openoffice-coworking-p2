package br.com.openoffice.service;

import br.com.openoffice.exception.DadosInvalidosException;
import br.com.openoffice.exception.PersistenciaException;
import br.com.openoffice.exception.RecursoNaoEncontradoException;
import br.com.openoffice.model.espaco.Espaco;
import br.com.openoffice.repository.EspacoRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Fotos e vídeos dos espaços. Os arquivos ficam na pasta de dados (data/midia/ID-DO-ESPACO),
 * com nome gerado pelo sistema: o nome enviado pelo usuário nunca vira caminho de arquivo.
 */
@Service
public class MidiaService {

    private static final Set<String> EXTENSOES = Set.of("jpg", "jpeg", "png", "webp", "gif", "mp4", "webm", "mov");
    private static final Pattern NOME_SEGURO = Pattern.compile("[A-Za-z0-9-]+\\.[a-z0-9]+");
    private static final Pattern ID_SEGURO = Pattern.compile("[A-Za-z0-9]+");

    private final Path base;
    private final EspacoRepository espacos;

    public MidiaService(@Value("${openoffice.data-dir:data}") String pastaDados, EspacoRepository espacos) {
        this.base = Path.of(pastaDados).toAbsolutePath().resolve("midia");
        this.espacos = espacos;
    }

    private Espaco espaco(String espacoId) {
        return espacos.buscarPorId(espacoId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Espaço " + espacoId + " não encontrado."));
    }

    public String salvar(String espacoId, MultipartFile arquivo) {
        Espaco e = espaco(espacoId);
        if (arquivo == null || arquivo.isEmpty()) {
            throw new DadosInvalidosException("Escolha uma foto ou um vídeo para enviar.");
        }
        String original = arquivo.getOriginalFilename() == null ? "" : arquivo.getOriginalFilename();
        int ponto = original.lastIndexOf('.');
        String ext = ponto < 0 ? "" : original.substring(ponto + 1).toLowerCase(Locale.ROOT);
        if (!EXTENSOES.contains(ext)) {
            throw new DadosInvalidosException("Formato não aceito em \"" + original
                    + "\". Envie fotos JPG, PNG ou WEBP, ou vídeos MP4 ou WEBM.");
        }
        String nome = UUID.randomUUID().toString().substring(0, 13) + "." + ("jpeg".equals(ext) ? "jpg" : ext);
        Path pasta = base.resolve(espacoId);
        try (InputStream in = arquivo.getInputStream()) {
            Files.createDirectories(pasta);
            Files.copy(in, pasta.resolve(nome), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ex) {
            throw new PersistenciaException("Não foi possível salvar o arquivo: " + ex.getMessage(), ex);
        }
        e.adicionarMidia(nome);
        espacos.salvar(e);
        return nome;
    }

    public void remover(String espacoId, String nome) {
        Espaco e = espaco(espacoId);
        e.removerMidia(nome);
        espacos.salvar(e);
        if (NOME_SEGURO.matcher(nome).matches()) {
            try {
                Files.deleteIfExists(base.resolve(espacoId).resolve(nome));
            } catch (IOException ignorado) {
                // O arquivo já saiu da galeria; se não der para apagar do disco, não atrapalha.
            }
        }
    }

    /** Caminho de um arquivo que pertence ao espaço (ou vazio, se o nome for inválido ou desconhecido). */
    public java.util.Optional<Path> arquivo(String espacoId, String nome) {
        if (!ID_SEGURO.matcher(espacoId).matches() || !NOME_SEGURO.matcher(nome).matches()) {
            return java.util.Optional.empty();
        }
        return espacos.buscarPorId(espacoId)
                .filter(e -> e.getMidias().contains(nome))
                .map(e -> base.resolve(espacoId).resolve(nome))
                .filter(Files::isRegularFile);
    }

    public static String url(String espacoId, String nome) {
        return "/midia/" + espacoId + "/" + nome;
    }
}
