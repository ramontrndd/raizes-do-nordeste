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
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalTime;
import java.time.OffsetDateTime;

@Entity
@Table(name = "unidade")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Unidade {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String nome;

    @Column(nullable = false, length = 80)
    private String cidade;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(nullable = false, length = 2)
    private String uf;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private Regiao regiao;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_cozinha", nullable = false, length = 10)
    private TipoCozinha tipoCozinha;

    @Column(name = "horario_abertura", nullable = false)
    private LocalTime horarioAbertura;

    @Column(name = "horario_fechamento", nullable = false)
    private LocalTime horarioFechamento;

    @Column(nullable = false)
    private boolean ativa = true;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private OffsetDateTime criadoEm;

    public static Unidade criar(String nome, String cidade, String uf, Regiao regiao, TipoCozinha tipoCozinha,
                                LocalTime abertura, LocalTime fechamento) {
        Unidade u = new Unidade();
        u.atualizar(nome, cidade, uf, regiao, tipoCozinha, abertura, fechamento);
        return u;
    }

    public void atualizar(String nome, String cidade, String uf, Regiao regiao, TipoCozinha tipoCozinha,
                          LocalTime abertura, LocalTime fechamento) {
        if (!abertura.isBefore(fechamento)) {
            throw new ValidacaoException("horarioFechamento", "Horário de fechamento deve ser posterior ao de abertura.");
        }
        this.nome = nome.trim();
        this.cidade = cidade.trim();
        this.uf = uf.toUpperCase();
        this.regiao = regiao;
        this.tipoCozinha = tipoCozinha;
        this.horarioAbertura = abertura;
        this.horarioFechamento = fechamento;
    }

    public void desativar() {
        this.ativa = false;
    }

    /** Unidade de cozinha reduzida não oferece produtos que exigem cozinha completa. */
    public boolean podeOferecer(Produto produto) {
        return !(produto.isExigeCozinhaCompleta() && tipoCozinha == TipoCozinha.REDUZIDA);
    }

    public boolean estaAbertaEm(LocalTime horario) {
        return !horario.isBefore(horarioAbertura) && horario.isBefore(horarioFechamento);
    }

    @PrePersist
    void aoCriar() {
        criadoEm = OffsetDateTime.now();
    }
}
