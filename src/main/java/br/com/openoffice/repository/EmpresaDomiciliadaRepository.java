package br.com.openoffice.repository;

import br.com.openoffice.model.enderecofiscal.EmpresaDomiciliada;
import br.com.openoffice.model.mensagem.Conversa;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public class EmpresaDomiciliadaRepository extends RepositorioJson<EmpresaDomiciliada> {

    public EmpresaDomiciliadaRepository(ArmazenamentoJson armazenamento) {
        super(armazenamento, "empresas_domiciliadas.json", EmpresaDomiciliada.class, "ED");
    }

    public Optional<EmpresaDomiciliada> porWhatsapp(String telefone) {
        String t = Conversa.normalizarTelefone(telefone);
        return filtrar(e -> e.getStatus().isNoEndereco()
                && Conversa.normalizarTelefone(e.getWhatsapp()).equals(t)).stream().findFirst();
    }

    public boolean existeCnpj(String cnpjFormatado) {
        return !filtrar(e -> e.getCnpj().equals(cnpjFormatado) && e.getStatus().isNoEndereco()).isEmpty();
    }
}
