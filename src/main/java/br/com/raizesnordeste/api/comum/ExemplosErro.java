package br.com.raizesnordeste.api.comum;

/** Exemplos de resposta de erro reutilizados na documentação OpenAPI. */
public final class ExemplosErro {

    private ExemplosErro() {
    }

    public static final String NAO_AUTENTICADO = """
            {"error":"NAO_AUTENTICADO","message":"Autenticação necessária.","details":[],
             "timestamp":"2026-12-05T12:00:00Z","path":"/produtos","requestId":"b1c2d3"}""";

    public static final String ACESSO_NEGADO = """
            {"error":"ACESSO_NEGADO","message":"Seu perfil não tem permissão para esta operação.","details":[],
             "timestamp":"2026-12-05T12:00:00Z","path":"/unidades/1/cardapio","requestId":"b1c2d3"}""";

    public static final String NAO_ENCONTRADO = """
            {"error":"RECURSO_NAO_ENCONTRADO","message":"Unidade não encontrado(a): 99","details":[],
             "timestamp":"2026-12-05T12:00:00Z","path":"/unidades/99","requestId":"b1c2d3"}""";

    public static final String VALIDACAO = """
            {"error":"VALIDACAO","message":"Um ou mais campos são inválidos.",
             "details":[{"field":"preco","issue":"Deve ser maior que zero"}],
             "timestamp":"2026-12-05T12:00:00Z","path":"/unidades/1/cardapio","requestId":"b1c2d3"}""";

    public static final String PAGINACAO_INVALIDA = """
            {"error":"VALIDACAO","message":"Deve estar entre 1 e 100.",
             "details":[{"field":"limit","issue":"Deve estar entre 1 e 100."}],
             "timestamp":"2026-12-05T12:00:00Z","path":"/produtos","requestId":"b1c2d3"}""";
}
