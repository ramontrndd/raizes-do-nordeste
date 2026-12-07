package br.com.raizesnordeste.domain.model;

/** Quem executa a operação: usado nas regras de acesso dos casos de uso. */
public record Solicitante(Long id, Perfil perfil, Long unidadeId) {

    public boolean ehCliente() {
        return perfil == Perfil.CLIENTE;
    }

    public boolean ehAdmin() {
        return perfil == Perfil.ADMIN;
    }

    /** ADMIN atua em todas as unidades; funcionário só na própria. */
    public boolean atuaNaUnidade(Long id) {
        return ehAdmin() || (!ehCliente() && id.equals(unidadeId));
    }
}
