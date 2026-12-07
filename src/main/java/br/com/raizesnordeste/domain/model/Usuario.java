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
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.OffsetDateTime;

@Entity
@Table(name = "usuario")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Usuario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String nome;

    @Column(nullable = false, length = 160, unique = true)
    private String email;

    @Column(name = "senha_hash", nullable = false, length = 100)
    private String senhaHash;

    @Column(length = 20)
    private String telefone;

    @Column(name = "data_nascimento")
    private LocalDate dataNascimento;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private Perfil perfil;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "unidade_id")
    private Unidade unidade;

    @Column(nullable = false)
    private boolean ativo = true;

    @Column(name = "anonimizado_em")
    private OffsetDateTime anonimizadoEm;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private OffsetDateTime criadoEm;

    @Column(name = "atualizado_em", nullable = false)
    private OffsetDateTime atualizadoEm;

    public static Usuario novoCliente(String nome, String email, String senhaHash, String telefone, LocalDate dataNascimento) {
        Usuario u = new Usuario();
        u.nome = nome.trim();
        u.email = normalizarEmail(email);
        u.senhaHash = senhaHash;
        u.telefone = telefone;
        u.dataNascimento = dataNascimento;
        u.perfil = Perfil.CLIENTE;
        return u;
    }

    public static String normalizarEmail(String email) {
        return email.trim().toLowerCase();
    }

    /** Data de nascimento só serve à segmentação da fidelidade: sai junto com o consentimento. */
    public void removerDataNascimento() {
        dataNascimento = null;
    }

    /**
     * Anonimização (LGPD): remove os dados pessoais e impede o login, mas mantém o registro
     * para preservar pedidos e pagamentos exigidos por obrigação legal.
     */
    public void anonimizar(String senhaHashDescartavel) {
        nome = "Cliente anonimizado";
        email = "anonimizado-" + id + "@anonimizado.invalid";
        senhaHash = senhaHashDescartavel;
        telefone = null;
        dataNascimento = null;
        ativo = false;
        anonimizadoEm = OffsetDateTime.now();
    }

    public boolean anonimizado() {
        return anonimizadoEm != null;
    }

    /** Usuário inativo ou anonimizado (LGPD) não pode mais autenticar. */
    public boolean podeAutenticar() {
        return ativo && anonimizadoEm == null;
    }

    @PrePersist
    void aoCriar() {
        criadoEm = OffsetDateTime.now();
        atualizadoEm = criadoEm;
    }

    @PreUpdate
    void aoAtualizar() {
        atualizadoEm = OffsetDateTime.now();
    }
}
