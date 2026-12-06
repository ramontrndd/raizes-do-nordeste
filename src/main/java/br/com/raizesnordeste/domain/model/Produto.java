package br.com.raizesnordeste.domain.model;

import br.com.raizesnordeste.domain.exception.ValidacaoException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.OffsetDateTime;

/** Produto do catálogo padronizado da rede. O preço é definido por unidade no cardápio. */
@Entity
@Table(name = "produto")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Produto {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120, unique = true)
    private String nome;

    @Column(length = 500)
    private String descricao;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CategoriaProduto categoria;

    @Column(name = "exige_cozinha_completa", nullable = false)
    private boolean exigeCozinhaCompleta;

    @Column(name = "disponivel_de")
    private LocalDate disponivelDe;

    @Column(name = "disponivel_ate")
    private LocalDate disponivelAte;

    @Column(nullable = false)
    private boolean ativo = true;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private OffsetDateTime criadoEm;

    public static Produto criar(String nome, String descricao, CategoriaProduto categoria, boolean exigeCozinhaCompleta,
                                LocalDate disponivelDe, LocalDate disponivelAte) {
        Produto p = new Produto();
        p.atualizar(nome, descricao, categoria, exigeCozinhaCompleta, disponivelDe, disponivelAte);
        return p;
    }

    public void atualizar(String nome, String descricao, CategoriaProduto categoria, boolean exigeCozinhaCompleta,
                          LocalDate disponivelDe, LocalDate disponivelAte) {
        if (disponivelDe != null && disponivelAte != null && disponivelDe.isAfter(disponivelAte)) {
            throw new ValidacaoException("disponivelAte", "Fim do período deve ser igual ou posterior ao início.");
        }
        this.nome = nome.trim();
        this.descricao = descricao;
        this.categoria = categoria;
        this.exigeCozinhaCompleta = exigeCozinhaCompleta;
        this.disponivelDe = disponivelDe;
        this.disponivelAte = disponivelAte;
    }

    public void desativar() {
        this.ativo = false;
    }

    /** Produto sazonal só é vendido dentro do período definido. */
    public boolean disponivelEm(LocalDate data) {
        return ativo
                && (disponivelDe == null || !data.isBefore(disponivelDe))
                && (disponivelAte == null || !data.isAfter(disponivelAte));
    }

    @PrePersist
    void aoCriar() {
        criadoEm = OffsetDateTime.now();
    }
}
