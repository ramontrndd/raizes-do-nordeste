package br.com.raizesnordeste.api.erro;

import br.com.raizesnordeste.api.erro.ErroResponse.DetalheErro;
import br.com.raizesnordeste.application.auth.CredenciaisInvalidasException;
import br.com.raizesnordeste.application.pagamento.GatewayIndisponivelException;
import br.com.raizesnordeste.domain.exception.AcessoNegadoException;
import br.com.raizesnordeste.domain.exception.RecursoNaoEncontradoException;
import br.com.raizesnordeste.domain.exception.RegraNegocioException;
import br.com.raizesnordeste.domain.exception.ValidacaoException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import tools.jackson.databind.exc.InvalidFormatException;
import tools.jackson.databind.exc.MismatchedInputException;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/** Converte todas as exceções no formato padrão de erro (ErroResponse). */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ErroResponse> validacao(MethodArgumentNotValidException ex, HttpServletRequest req) {
        List<DetalheErro> detalhes = ex.getBindingResult().getFieldErrors().stream()
                .map(e -> new DetalheErro(e.getField(), e.getDefaultMessage()))
                .toList();
        return responder(HttpStatus.UNPROCESSABLE_CONTENT, "VALIDACAO", "Um ou mais campos são inválidos.", detalhes, req);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    ResponseEntity<ErroResponse> validacaoParametros(ConstraintViolationException ex, HttpServletRequest req) {
        List<DetalheErro> detalhes = ex.getConstraintViolations().stream()
                .map(v -> new DetalheErro(ultimoNo(v.getPropertyPath().toString()), v.getMessage()))
                .toList();
        return responder(HttpStatus.UNPROCESSABLE_CONTENT, "VALIDACAO", "Um ou mais parâmetros são inválidos.", detalhes, req);
    }

    @ExceptionHandler(ValidacaoException.class)
    ResponseEntity<ErroResponse> validacaoNegocio(ValidacaoException ex, HttpServletRequest req) {
        return responder(HttpStatus.UNPROCESSABLE_CONTENT, "VALIDACAO", ex.getMessage(),
                List.of(new DetalheErro(ex.getCampo(), ex.getMessage())), req);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ErroResponse> corpoInvalido(HttpMessageNotReadableException ex, HttpServletRequest req) {
        // Valor de enum ou tipo inválido em um campo conhecido: trata como erro de validação (422)
        if (ex.getCause() instanceof MismatchedInputException mie && !mie.getPath().isEmpty()) {
            String campo = mie.getPath().stream()
                    .map(r -> r.getPropertyName() != null ? r.getPropertyName() : "[" + r.getIndex() + "]")
                    .collect(Collectors.joining(".")).replace(".[", "[");
            String problema = "Valor inválido";
            if (mie instanceof InvalidFormatException ife && ife.getTargetType() != null && ife.getTargetType().isEnum()) {
                problema = "Valor inválido. Aceitos: " + Arrays.toString(ife.getTargetType().getEnumConstants());
            }
            return responder(HttpStatus.UNPROCESSABLE_CONTENT, "VALIDACAO", "Um ou mais campos são inválidos.",
                    List.of(new DetalheErro(campo, problema)), req);
        }
        return responder(HttpStatus.BAD_REQUEST, "REQUISICAO_INVALIDA", "Corpo da requisição ausente ou malformado.", null, req);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<ErroResponse> parametroTipo(MethodArgumentTypeMismatchException ex, HttpServletRequest req) {
        return responder(HttpStatus.BAD_REQUEST, "PARAMETRO_INVALIDO", "Parâmetro com formato inválido.",
                List.of(new DetalheErro(ex.getName(), "Valor inválido: " + ex.getValue())), req);
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    ResponseEntity<ErroResponse> parametroAusente(MissingServletRequestParameterException ex, HttpServletRequest req) {
        return responder(HttpStatus.BAD_REQUEST, "PARAMETRO_AUSENTE", "Parâmetro obrigatório ausente.",
                List.of(new DetalheErro(ex.getParameterName(), "Obrigatório")), req);
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    ResponseEntity<ErroResponse> headerAusente(MissingRequestHeaderException ex, HttpServletRequest req) {
        return responder(HttpStatus.BAD_REQUEST, "PARAMETRO_AUSENTE", "Header obrigatório ausente.",
                List.of(new DetalheErro(ex.getHeaderName(), "Obrigatório")), req);
    }

    @ExceptionHandler(CredenciaisInvalidasException.class)
    ResponseEntity<ErroResponse> credenciais(CredenciaisInvalidasException ex, HttpServletRequest req) {
        return responder(HttpStatus.UNAUTHORIZED, "CREDENCIAIS_INVALIDAS", ex.getMessage(), null, req);
    }

    @ExceptionHandler(AuthenticationException.class)
    ResponseEntity<ErroResponse> naoAutenticado(AuthenticationException ex, HttpServletRequest req) {
        return responder(HttpStatus.UNAUTHORIZED, "NAO_AUTENTICADO", "Autenticação necessária.", null, req);
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ErroResponse> acessoNegado(AccessDeniedException ex, HttpServletRequest req) {
        return responder(HttpStatus.FORBIDDEN, "ACESSO_NEGADO", "Seu perfil não tem permissão para esta operação.", null, req);
    }

    @ExceptionHandler(AcessoNegadoException.class)
    ResponseEntity<ErroResponse> acessoNegadoNegocio(AcessoNegadoException ex, HttpServletRequest req) {
        return responder(HttpStatus.FORBIDDEN, "ACESSO_NEGADO", ex.getMessage(), null, req);
    }

    @ExceptionHandler(RecursoNaoEncontradoException.class)
    ResponseEntity<ErroResponse> naoEncontrado(RecursoNaoEncontradoException ex, HttpServletRequest req) {
        return responder(HttpStatus.NOT_FOUND, "RECURSO_NAO_ENCONTRADO", ex.getMessage(), null, req);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    ResponseEntity<ErroResponse> rotaInexistente(NoResourceFoundException ex, HttpServletRequest req) {
        return responder(HttpStatus.NOT_FOUND, "RECURSO_NAO_ENCONTRADO", "Rota não encontrada.", null, req);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    ResponseEntity<ErroResponse> metodo(HttpRequestMethodNotSupportedException ex, HttpServletRequest req) {
        return responder(HttpStatus.METHOD_NOT_ALLOWED, "METODO_NAO_SUPORTADO",
                "Método " + ex.getMethod() + " não suportado nesta rota.", null, req);
    }

    @ExceptionHandler(RegraNegocioException.class)
    ResponseEntity<ErroResponse> regraNegocio(RegraNegocioException ex, HttpServletRequest req) {
        return responder(HttpStatus.CONFLICT, ex.getCodigo(), ex.getMessage(), null, req);
    }

    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    ResponseEntity<ErroResponse> concorrencia(ObjectOptimisticLockingFailureException ex, HttpServletRequest req) {
        return responder(HttpStatus.CONFLICT, "CONFLITO_CONCORRENCIA",
                "O registro foi alterado por outra operação. Tente novamente.", null, req);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ErroResponse> integridade(DataIntegrityViolationException ex, HttpServletRequest req) {
        log.warn("Violação de integridade: {}", ex.getMostSpecificCause().getMessage());
        return responder(HttpStatus.CONFLICT, "CONFLITO", "A operação conflita com o estado atual dos dados.", null, req);
    }

    @ExceptionHandler(GatewayIndisponivelException.class)
    ResponseEntity<ErroResponse> gatewayIndisponivel(GatewayIndisponivelException ex, HttpServletRequest req) {
        return responder(HttpStatus.SERVICE_UNAVAILABLE, "GATEWAY_INDISPONIVEL", ex.getMessage(), null, req);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ErroResponse> inesperado(Exception ex, HttpServletRequest req) {
        log.error("Erro inesperado em {} {}", req.getMethod(), req.getRequestURI(), ex);
        return responder(HttpStatus.INTERNAL_SERVER_ERROR, "ERRO_INTERNO", "Erro interno. Tente novamente mais tarde.", null, req);
    }

    private ResponseEntity<ErroResponse> responder(HttpStatus status, String erro, String mensagem,
                                                   List<DetalheErro> detalhes, HttpServletRequest req) {
        return ResponseEntity.status(status).body(ErroResponse.of(erro, mensagem, detalhes, req.getRequestURI()));
    }

    private String ultimoNo(String caminho) {
        int i = caminho.lastIndexOf('.');
        return i >= 0 ? caminho.substring(i + 1) : caminho;
    }
}
