package br.com.raizesnordeste.domain.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

/** Registro imutável de concessão ou revogação de consentimento (LGPD). */
@Entity
@Table(name = "consentimento")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Consentimento {

    public static final String VERSAO_TERMO_ATUAL = "1.0";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private FinalidadeConsentimento finalidade;

    @Column(name = "versao_termo", nullable = false, length = 10)
    private String versaoTermo;

    @Column(nullable = false)
    private boolean concedido;

    @Column(name = "ip_origem", length = 45)
    private String ipOrigem;

    @Column(name = "registrado_em", nullable = false, updatable = false)
    private OffsetDateTime registradoEm;

    public static Consentimento registrar(Usuario usuario, FinalidadeConsentimento finalidade, boolean concedido, String ipOrigem) {
        Consentimento c = new Consentimento();
        c.usuario = usuario;
        c.finalidade = finalidade;
        c.versaoTermo = VERSAO_TERMO_ATUAL;
        c.concedido = concedido;
        c.ipOrigem = ipOrigem;
        return c;
    }

    @PrePersist
    void aoCriar() {
        registradoEm = OffsetDateTime.now();
    }
}
