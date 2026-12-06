package br.com.raizesnordeste.application.catalogo;

import br.com.raizesnordeste.domain.exception.RecursoNaoEncontradoException;
import br.com.raizesnordeste.domain.model.Regiao;
import br.com.raizesnordeste.domain.model.TipoCozinha;
import br.com.raizesnordeste.domain.model.Unidade;
import br.com.raizesnordeste.infrastructure.persistence.UnidadeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalTime;

@Service
@RequiredArgsConstructor
public class UnidadeService {

    public record DadosUnidade(String nome, String cidade, String uf, Regiao regiao, TipoCozinha tipoCozinha,
                               LocalTime horarioAbertura, LocalTime horarioFechamento) {
    }

    private final UnidadeRepository unidadeRepository;

    @Transactional(readOnly = true)
    public Page<Unidade> listarAtivas(Pageable pageable) {
        return unidadeRepository.findByAtivaTrue(pageable);
    }

    @Transactional(readOnly = true)
    public Unidade buscar(Long id) {
        return unidadeRepository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Unidade", id));
    }

    @Transactional
    public Unidade criar(DadosUnidade d) {
        return unidadeRepository.save(Unidade.criar(d.nome(), d.cidade(), d.uf(), d.regiao(), d.tipoCozinha(),
                d.horarioAbertura(), d.horarioFechamento()));
    }

    @Transactional
    public Unidade atualizar(Long id, DadosUnidade d) {
        Unidade unidade = buscar(id);
        unidade.atualizar(d.nome(), d.cidade(), d.uf(), d.regiao(), d.tipoCozinha(),
                d.horarioAbertura(), d.horarioFechamento());
        return unidade;
    }

    @Transactional
    public void desativar(Long id) {
        buscar(id).desativar();
    }
}
