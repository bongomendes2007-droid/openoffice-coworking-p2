package br.com.openoffice.repository;

import br.com.openoffice.model.mensagem.Conversa;
import org.springframework.stereotype.Repository;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

@Repository
public class ConversaRepository extends RepositorioJson<Conversa> {

    public ConversaRepository(ArmazenamentoJson armazenamento) {
        super(armazenamento, "conversas.json", Conversa.class, "CV");
    }

    public Optional<Conversa> porTelefone(String telefone) {
        String t = Conversa.normalizarTelefone(telefone);
        return filtrar(c -> c.getTelefone().equals(t)).stream().findFirst();
    }

    public List<Conversa> recentes() {
        return listarTodos().stream()
                .sorted(Comparator.comparing(Conversa::getAtualizadaEm, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }
}
