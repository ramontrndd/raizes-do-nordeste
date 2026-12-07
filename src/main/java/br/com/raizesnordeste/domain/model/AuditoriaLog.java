package br.com.raizesnordeste.domain.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.ColumnTransformer;
import org.hibernate.annotations.Immutable;

import java.time.OffsetDateTime;

/** Registro de ação sensível. Somente inserção (o banco também bloqueia UPDATE e DELETE). */
@Entity
@Immutable
@Table(name = "auditoria_log")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AuditoriaLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "usuario_id")
    private Long usuarioId;

    @Column(nullable = false, length = 50)
    private String acao;

    @Column(nullable = false, length = 50)
    private String entidade;

    @Column(name = "entidade_id", length = 50)
    private String entidadeId;

    @ColumnTransformer(read = "detalhes::text", write = "?::jsonb")
    @Column(columnDefinition = "jsonb")
    private String detalhes;

    @Column(name = "ip_origem", length = 45)
    private String ipOrigem;

    @Column(name = "request_id", length = 36)
    private String requestId;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private OffsetDateTime criadoEm;

    public static AuditoriaLog registrar(Long usuarioId, String acao, String entidade, String entidadeId,
                                         String detalhesJson, String ipOrigem, String requestId) {
        AuditoriaLog a = new AuditoriaLog();
        a.usuarioId = usuarioId;
        a.acao = acao;
        a.entidade = entidade;
        a.entidadeId = entidadeId;
        a.detalhes = detalhesJson;
        a.ipOrigem = ipOrigem;
        a.requestId = requestId;
        return a;
    }

    @PrePersist
    void aoCriar() {
        criadoEm = OffsetDateTime.now();
    }
}
