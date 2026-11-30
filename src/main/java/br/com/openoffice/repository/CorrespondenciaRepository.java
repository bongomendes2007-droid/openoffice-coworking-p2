package br.com.openoffice.repository;

import br.com.openoffice.model.enderecofiscal.Correspondencia;
import org.springframework.stereotype.Repository;

import java.util.Comparator;
import java.util.List;

@Repository
public class CorrespondenciaRepository extends RepositorioJson<Correspondencia> {

    public CorrespondenciaRepository(ArmazenamentoJson armazenamento) {
        super(armazenamento, "correspondencias.json", Correspondencia.class, "CR");
    }

    public List<Correspondencia> daEmpresa(String empresaId) {
        return filtrar(c -> c.getEmpresaId().equals(empresaId)).stream()
                .sorted(Comparator.comparing(Correspondencia::getRecebidaEm).reversed())
                .toList();
    }

    public List<Correspondencia> pendentes() {
        return filtrar(c -> c.getStatus().isPendente()).stream()
                .sorted(Comparator.comparing((Correspondencia c) -> !c.getTipo().isUrgente())
                        .thenComparing(Correspondencia::getRecebidaEm))
                .toList();
    }

    public List<Correspondencia> recentes() {
        return listarTodos().stream()
                .sorted(Comparator.comparing(Correspondencia::getRecebidaEm).reversed())
                .toList();
    }
}
