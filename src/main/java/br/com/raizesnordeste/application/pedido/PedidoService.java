package br.com.raizesnordeste.application.pedido;

import br.com.raizesnordeste.application.auditoria.AuditoriaService;
import br.com.raizesnordeste.application.catalogo.ProdutoService;
import br.com.raizesnordeste.application.eventos.EventosPedido;
import br.com.raizesnordeste.application.eventos.PedidoEvento;
import br.com.raizesnordeste.application.fidelidade.FidelidadeService;
import br.com.raizesnordeste.application.pagamento.PagamentoService;
import br.com.raizesnordeste.application.catalogo.UnidadeService;
import br.com.raizesnordeste.domain.exception.AcessoNegadoException;
import br.com.raizesnordeste.domain.exception.RecursoNaoEncontradoException;
import br.com.raizesnordeste.domain.exception.RegraNegocioException;
import br.com.raizesnordeste.domain.exception.ValidacaoException;
import br.com.raizesnordeste.domain.model.CanalPedido;
import br.com.raizesnordeste.domain.model.CardapioUnidade;
import br.com.raizesnordeste.domain.model.Estoque;
import br.com.raizesnordeste.domain.model.FormaPagamento;
import br.com.raizesnordeste.domain.model.ItemPedido;
import br.com.raizesnordeste.domain.model.Pedido;
import br.com.raizesnordeste.domain.model.Perfil;
import br.com.raizesnordeste.domain.model.Produto;
import br.com.raizesnordeste.domain.model.Solicitante;
import br.com.raizesnordeste.domain.model.StatusPedido;
import br.com.raizesnordeste.domain.model.Unidade;
import br.com.raizesnordeste.infrastructure.persistence.CardapioUnidadeRepository;
import br.com.raizesnordeste.infrastructure.persistence.EstoqueRepository;
import br.com.raizesnordeste.infrastructure.persistence.MovimentacaoEstoqueRepository;
import br.com.raizesnordeste.infrastructure.persistence.PedidoRepository;
import br.com.raizesnordeste.infrastructure.persistence.UsuarioRepository;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.hibernate.Hibernate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class PedidoService {

    public record ItemSolicitado(Long produtoId, int quantidade) {
    }

    public record NovoPedido(Long unidadeId, Long clienteId, CanalPedido canalPedido, FormaPagamento formaPagamento,
                             List<ItemSolicitado> itens, Integer pontosResgatar) {
    }

    public record Filtro(Long unidadeId, CanalPedido canalPedido, StatusPedido status) {
    }

    private final UnidadeService unidadeService;
    private final ProdutoService produtoService;
    private final CardapioUnidadeRepository cardapioRepository;
    private final EstoqueRepository estoqueRepository;
    private final MovimentacaoEstoqueRepository movimentacaoRepository;
    private final PedidoRepository pedidoRepository;
    private final UsuarioRepository usuarioRepository;
    private final AuditoriaService auditoriaService;
    private final AcessoPedido acessoPedido;
    private final PagamentoService pagamentoService;
    private final FidelidadeService fidelidadeService;
    private final EventosPedido eventosPedido;
    private final Clock clock;

    // Pode ser desligado para demonstrações fora do horário das unidades (VALIDAR_HORARIO_FUNCIONAMENTO=false)
    @Value("${app.pedidos.validar-horario-funcionamento:true}")
    private boolean validarHorario;

    // Quem pode levar o pedido a cada status pelo endpoint de status. PAGO e CANCELADO têm fluxos próprios.
    private static final Map<StatusPedido, Set<Perfil>> PERFIS_POR_STATUS = Map.of(
            StatusPedido.EM_PREPARO, Set.of(Perfil.COZINHA, Perfil.GERENTE, Perfil.ADMIN),
            StatusPedido.PRONTO, Set.of(Perfil.COZINHA, Perfil.GERENTE, Perfil.ADMIN),
            StatusPedido.ENTREGUE, Set.of(Perfil.ATENDENTE, Perfil.GERENTE, Perfil.ADMIN));

    /**
     * Cria o pedido e baixa o estoque na mesma transação. Qualquer falha (produto indisponível,
     * estoque insuficiente) desfaz tudo, inclusive as baixas já feitas.
     */
    @Transactional
    public Pedido criar(NovoPedido dados, Solicitante solicitante) {
        Long clienteId = definirCliente(dados, solicitante);
        Unidade unidade = unidadeService.buscar(dados.unidadeId());
        validarFuncionamento(unidade);

        Pedido pedido = Pedido.abrir(unidade, clienteId, solicitante.id(), dados.canalPedido(), dados.formaPagamento());
        LocalDate hoje = LocalDate.now(clock);
        for (ItemSolicitado solicitado : dados.itens()) {
            Produto produto = produtoService.buscar(solicitado.produtoId());
            CardapioUnidade item = cardapioRepository.findByUnidadeIdAndProdutoId(unidade.getId(), produto.getId())
                    .filter(c -> c.isAtivo() && produto.disponivelEm(hoje) && unidade.podeOferecer(produto))
                    .orElseThrow(() -> new RegraNegocioException("PRODUTO_INDISPONIVEL_NA_UNIDADE",
                            produto.getNome() + " não está disponível no cardápio desta unidade."));
            pedido.adicionarItem(produto, solicitado.quantidade(), item.getPreco());
        }
        if (dados.pontosResgatar() != null && dados.pontosResgatar() > 0) {
            fidelidadeService.aplicarResgate(pedido, dados.pontosResgatar());
        }
        pedidoRepository.save(pedido);
        fidelidadeService.registrarResgate(pedido);

        // Ordem fixa por produto evita deadlock entre pedidos simultâneos com os mesmos itens
        for (ItemPedido item : itensOrdenados(pedido)) {
            Estoque estoque = estoqueRepository.buscarParaAtualizacao(unidade.getId(), item.getProduto().getId())
                    .orElseThrow(() -> new RegraNegocioException("ESTOQUE_INSUFICIENTE",
                            "Estoque insuficiente para " + item.getProduto().getNome() + ". Disponível: 0."));
            movimentacaoRepository.save(estoque.baixarPorVenda(item.getQuantidade(), pedido.getId()));
        }

        Map<String, Object> detalhes = new LinkedHashMap<>();
        detalhes.put("unidadeId", unidade.getId());
        detalhes.put("canalPedido", pedido.getCanalPedido());
        detalhes.put("itens", pedido.getItens().size());
        detalhes.put("total", pedido.getTotal());
        detalhes.put("pontosResgatados", pedido.getPontosResgatados());
        auditoriaService.registrar(solicitante.id(), "PEDIDO_CRIADO", "PEDIDO", pedido.getId(), detalhes);
        eventosPedido.registrar(PedidoEvento.PEDIDO_CRIADO, pedido);
        return pedido;
    }

    @Transactional(readOnly = true)
    public Page<Pedido> listar(Filtro filtro, Solicitante solicitante, Pageable pageable) {
        Long unidadeId = filtro.unidadeId();
        Long clienteId = null;
        if (solicitante.ehCliente()) {
            clienteId = solicitante.id();
        } else if (!solicitante.ehAdmin()) {
            if (unidadeId != null && !unidadeId.equals(solicitante.unidadeId())) {
                throw new AcessoNegadoException("Funcionário só consulta pedidos da própria unidade.");
            }
            unidadeId = solicitante.unidadeId();
        }
        return pedidoRepository.findAll(especificacao(unidadeId, clienteId, filtro), pageable);
    }

    @Transactional(readOnly = true)
    public Pedido detalhar(Long id, Solicitante solicitante) {
        Pedido pedido = acessoPedido.buscar(id, solicitante);
        // Carrega as associações ainda dentro da transação (open-in-view desligado).
        // Os getters devolvem listas imutáveis, por isso a coleção é percorrida em vez de usar Hibernate.initialize.
        Hibernate.initialize(pedido.getUnidade());
        pedido.getItens().forEach(i -> Hibernate.initialize(i.getProduto()));
        pedido.getHistorico().size();
        return pedido;
    }

    @Transactional
    public Pedido cancelar(Long id, String motivo, Solicitante solicitante) {
        Pedido pedido = acessoPedido.buscarParaAtualizacao(id, solicitante);
        StatusPedido anterior = pedido.getStatus();
        if (solicitante.ehCliente() && anterior == StatusPedido.PAGO) {
            throw new RegraNegocioException("CANCELAMENTO_NAO_PERMITIDO",
                    "Após o pagamento, o cancelamento deve ser solicitado ao atendimento da unidade.");
        }
        pedido.cancelar(motivo, solicitante.id());
        if (anterior == StatusPedido.PAGO) {
            pagamentoService.estornarAprovado(pedido, solicitante.id());
        }
        fidelidadeService.estornarPedido(pedido);

        for (ItemPedido item : itensOrdenados(pedido)) {
            estoqueRepository.buscarParaAtualizacao(pedido.getUnidade().getId(), item.getProduto().getId())
                    .ifPresent(e -> movimentacaoRepository.save(e.estornarVenda(item.getQuantidade(), pedido.getId())));
        }

        Map<String, Object> detalhes = new LinkedHashMap<>();
        detalhes.put("statusAnterior", anterior);
        detalhes.put("motivo", motivo);
        auditoriaService.registrar(solicitante.id(), "PEDIDO_CANCELADO", "PEDIDO", pedido.getId(), detalhes);
        eventosPedido.registrar(PedidoEvento.PEDIDO_CANCELADO, pedido);
        return detalhar(id, solicitante);
    }

    /** Avanço operacional: cozinha prepara, atendente entrega. A transição em si é validada no domínio. */
    @Transactional
    public Pedido alterarStatus(Long id, StatusPedido novo, Solicitante solicitante) {
        Set<Perfil> permitidos = PERFIS_POR_STATUS.get(novo);
        if (permitidos == null) {
            throw new ValidacaoException("status", novo == StatusPedido.PAGO
                    ? "O status PAGO é definido pela confirmação do pagamento."
                    : "Use POST /pedidos/{id}/cancelar para cancelar.");
        }
        if (!permitidos.contains(solicitante.perfil())) {
            throw new AcessoNegadoException("O perfil " + solicitante.perfil() + " não pode mudar o pedido para " + novo + ".");
        }
        Pedido pedido = acessoPedido.buscarParaAtualizacao(id, solicitante);
        StatusPedido anterior = pedido.getStatus();
        pedido.mudarStatus(novo, solicitante.id());

        Map<String, Object> detalhes = new LinkedHashMap<>();
        detalhes.put("de", anterior);
        detalhes.put("para", novo);
        auditoriaService.registrar(solicitante.id(), "PEDIDO_STATUS_ALTERADO", "PEDIDO", pedido.getId(), detalhes);
        eventosPedido.registrar("PEDIDO_" + novo.name(), pedido);
        return detalhar(id, solicitante);
    }

    private Long definirCliente(NovoPedido dados, Solicitante solicitante) {
        if (solicitante.ehCliente()) {
            if (dados.canalPedido() == CanalPedido.BALCAO) {
                throw new ValidacaoException("canalPedido", "O canal BALCAO é exclusivo do atendimento presencial.");
            }
            return solicitante.id();
        }
        if (!solicitante.atuaNaUnidade(dados.unidadeId())) {
            throw new AcessoNegadoException("Funcionário só registra pedidos da própria unidade.");
        }
        if (dados.clienteId() == null) {
            return null;
        }
        return usuarioRepository.findById(dados.clienteId())
                .filter(u -> u.getPerfil() == Perfil.CLIENTE && u.podeAutenticar())
                .map(u -> u.getId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Cliente", dados.clienteId()));
    }

    private void validarFuncionamento(Unidade unidade) {
        if (!unidade.isAtiva()) {
            throw new RegraNegocioException("UNIDADE_INATIVA", "A unidade não está recebendo pedidos.");
        }
        if (validarHorario && !unidade.estaAbertaEm(LocalTime.now(clock))) {
            throw new RegraNegocioException("UNIDADE_FECHADA", "A unidade funciona das "
                    + unidade.getHorarioAbertura() + " às " + unidade.getHorarioFechamento() + ".");
        }
    }

    private List<ItemPedido> itensOrdenados(Pedido pedido) {
        List<ItemPedido> itens = new ArrayList<>(pedido.getItens());
        itens.sort(Comparator.comparing(i -> i.getProduto().getId()));
        return itens;
    }

    private Specification<Pedido> especificacao(Long unidadeId, Long clienteId, Filtro filtro) {
        return (root, query, cb) -> {
            List<Predicate> condicoes = new ArrayList<>();
            if (unidadeId != null) {
                condicoes.add(cb.equal(root.get("unidade").get("id"), unidadeId));
            }
            if (clienteId != null) {
                condicoes.add(cb.equal(root.get("clienteId"), clienteId));
            }
            if (filtro.canalPedido() != null) {
                condicoes.add(cb.equal(root.get("canalPedido"), filtro.canalPedido()));
            }
            if (filtro.status() != null) {
                condicoes.add(cb.equal(root.get("status"), filtro.status()));
            }
            return cb.and(condicoes.toArray(Predicate[]::new));
        };
    }
}
