--liquibase formatted sql

-- =====================================================================
--  Dados iniciais de demonstração (context: seed).
--  Não são aplicados quando LIQUIBASE_CONTEXTS não inclui "seed".
--  Senha de todos os usuários: Senha@123 (hash BCrypt abaixo).
-- =====================================================================

--changeset raizes-do-nordeste:900-seed-unidades context:seed
INSERT INTO unidade (nome, cidade, uf, regiao, tipo_cozinha, horario_abertura, horario_fechamento) VALUES
    ('Raízes Recife - Boa Viagem',  'Recife',    'PE', 'NORDESTE', 'COMPLETA', '06:00', '22:00'),
    ('Raízes Fortaleza - Aldeota',  'Fortaleza', 'CE', 'NORDESTE', 'COMPLETA', '06:00', '22:00'),
    ('Raízes São Paulo - Paulista', 'São Paulo', 'SP', 'SUDESTE',  'REDUZIDA', '07:00', '20:00');
--rollback DELETE FROM unidade;

--changeset raizes-do-nordeste:900-seed-produtos context:seed
INSERT INTO produto (nome, descricao, categoria, exige_cozinha_completa, disponivel_de, disponivel_ate) VALUES
    ('Tapioca de Carne de Sol com Queijo Coalho', 'Tapioca recheada com carne de sol desfiada e queijo coalho', 'TAPIOCA',   FALSE, NULL, NULL),
    ('Tapioca de Coco com Leite Condensado',      'Tapioca doce com coco ralado e leite condensado',            'TAPIOCA',   FALSE, NULL, NULL),
    ('Cuscuz Recheado com Charque',               'Cuscuz de milho recheado com charque acebolada',             'CUSCUZ',    TRUE,  NULL, NULL),
    ('Cuscuz com Ovo e Manteiga de Garrafa',      'Cuscuz de milho com ovo frito e manteiga de garrafa',        'CUSCUZ',    FALSE, NULL, NULL),
    ('Baião de Dois',                             'Arroz, feijão verde, queijo coalho e nata',                  'PRATO',     TRUE,  NULL, NULL),
    ('Coxinha de Charque',                        'Coxinha recheada com charque',                               'SALGADO',   FALSE, NULL, NULL),
    ('Bolo de Macaxeira',                         'Fatia de bolo de macaxeira com coco',                        'BOLO',      FALSE, NULL, NULL),
    ('Suco de Cajá',                              'Suco natural de cajá (500 ml)',                              'BEBIDA',    FALSE, NULL, NULL),
    ('Café Coado',                                'Café passado na hora (200 ml)',                              'CAFE',      FALSE, NULL, NULL),
    ('Canjica Junina',                            'Canjica de milho com canela - produto sazonal junino',       'SOBREMESA', FALSE, '2026-06-01', '2026-07-31');
--rollback DELETE FROM produto;

--changeset raizes-do-nordeste:900-seed-usuarios context:seed
INSERT INTO usuario (nome, email, senha_hash, telefone, data_nascimento, perfil, unidade_id) VALUES
    ('Administrador Matriz', 'admin@raizes.example',            '$2a$10$91x9SbSF4811LVew3/Jmu.LUAr8IMMmhFsEEuy30HaIEv6AiPTRxO', NULL,          NULL,         'ADMIN',     NULL),
    ('Gerente Recife',       'gerente.recife@raizes.example',   '$2a$10$91x9SbSF4811LVew3/Jmu.LUAr8IMMmhFsEEuy30HaIEv6AiPTRxO', NULL,          NULL,         'GERENTE',   (SELECT id FROM unidade WHERE nome = 'Raízes Recife - Boa Viagem')),
    ('Atendente Recife',     'atendente.recife@raizes.example', '$2a$10$91x9SbSF4811LVew3/Jmu.LUAr8IMMmhFsEEuy30HaIEv6AiPTRxO', NULL,          NULL,         'ATENDENTE', (SELECT id FROM unidade WHERE nome = 'Raízes Recife - Boa Viagem')),
    ('Cozinha Recife',       'cozinha.recife@raizes.example',   '$2a$10$91x9SbSF4811LVew3/Jmu.LUAr8IMMmhFsEEuy30HaIEv6AiPTRxO', NULL,          NULL,         'COZINHA',   (SELECT id FROM unidade WHERE nome = 'Raízes Recife - Boa Viagem')),
    ('Gerente São Paulo',    'gerente.sp@raizes.example',       '$2a$10$91x9SbSF4811LVew3/Jmu.LUAr8IMMmhFsEEuy30HaIEv6AiPTRxO', NULL,          NULL,         'GERENTE',   (SELECT id FROM unidade WHERE nome = 'Raízes São Paulo - Paulista')),
    ('Maria Cliente',        'maria@cliente.example',           '$2a$10$91x9SbSF4811LVew3/Jmu.LUAr8IMMmhFsEEuy30HaIEv6AiPTRxO', '81999990000', '1990-05-10', 'CLIENTE',   NULL),
    ('João Cliente',         'joao@cliente.example',            '$2a$10$91x9SbSF4811LVew3/Jmu.LUAr8IMMmhFsEEuy30HaIEv6AiPTRxO', NULL,          NULL,         'CLIENTE',   NULL);

-- Maria consentiu com o programa de fidelidade; João não (não acumula pontos)
INSERT INTO consentimento (usuario_id, finalidade, versao_termo, concedido, ip_origem) VALUES
    ((SELECT id FROM usuario WHERE email = 'maria@cliente.example'), 'FIDELIDADE', '1.0', TRUE, '127.0.0.1');
--rollback DELETE FROM consentimento;
--rollback DELETE FROM usuario;

--changeset raizes-do-nordeste:900-seed-cardapios context:seed
--comment: O preço varia por unidade. São Paulo (cozinha REDUZIDA) não oferece itens que exigem cozinha completa
INSERT INTO cardapio_unidade (unidade_id, produto_id, preco)
SELECT u.id, p.id, v.preco
FROM (VALUES
    ('Raízes Recife - Boa Viagem',  'Tapioca de Carne de Sol com Queijo Coalho', 22.90),
    ('Raízes Recife - Boa Viagem',  'Tapioca de Coco com Leite Condensado',      16.90),
    ('Raízes Recife - Boa Viagem',  'Cuscuz Recheado com Charque',               24.90),
    ('Raízes Recife - Boa Viagem',  'Cuscuz com Ovo e Manteiga de Garrafa',      14.90),
    ('Raízes Recife - Boa Viagem',  'Baião de Dois',                             32.90),
    ('Raízes Recife - Boa Viagem',  'Coxinha de Charque',                         8.90),
    ('Raízes Recife - Boa Viagem',  'Bolo de Macaxeira',                          9.90),
    ('Raízes Recife - Boa Viagem',  'Suco de Cajá',                              10.90),
    ('Raízes Recife - Boa Viagem',  'Café Coado',                                 5.90),
    ('Raízes Recife - Boa Viagem',  'Canjica Junina',                            11.90),
    ('Raízes Fortaleza - Aldeota',  'Tapioca de Carne de Sol com Queijo Coalho', 23.90),
    ('Raízes Fortaleza - Aldeota',  'Cuscuz Recheado com Charque',               25.90),
    ('Raízes Fortaleza - Aldeota',  'Baião de Dois',                             33.90),
    ('Raízes Fortaleza - Aldeota',  'Bolo de Macaxeira',                          9.90),
    ('Raízes Fortaleza - Aldeota',  'Suco de Cajá',                              10.90),
    ('Raízes Fortaleza - Aldeota',  'Café Coado',                                 5.90),
    ('Raízes São Paulo - Paulista', 'Tapioca de Carne de Sol com Queijo Coalho', 27.90),
    ('Raízes São Paulo - Paulista', 'Tapioca de Coco com Leite Condensado',      19.90),
    ('Raízes São Paulo - Paulista', 'Cuscuz com Ovo e Manteiga de Garrafa',      17.90),
    ('Raízes São Paulo - Paulista', 'Coxinha de Charque',                        10.90),
    ('Raízes São Paulo - Paulista', 'Bolo de Macaxeira',                         11.90),
    ('Raízes São Paulo - Paulista', 'Suco de Cajá',                              13.90),
    ('Raízes São Paulo - Paulista', 'Café Coado',                                 7.90)
) AS v (unidade, produto, preco)
JOIN unidade u ON u.nome = v.unidade
JOIN produto p ON p.nome = v.produto;
--rollback DELETE FROM cardapio_unidade;

--changeset raizes-do-nordeste:900-seed-estoques context:seed
--comment: Estoque inicial de 50 por item, com exceções para os cenários de teste
-- Bolo de Macaxeira em Recife = 2 (provoca ESTOQUE_INSUFICIENTE) e Suco de Cajá em Fortaleza = 0 (esgotado)
INSERT INTO estoque (unidade_id, produto_id, quantidade)
SELECT c.unidade_id, c.produto_id,
       CASE
           WHEN u.nome = 'Raízes Recife - Boa Viagem' AND p.nome = 'Bolo de Macaxeira' THEN 2
           WHEN u.nome = 'Raízes Fortaleza - Aldeota' AND p.nome = 'Suco de Cajá'      THEN 0
           ELSE 50
       END
FROM cardapio_unidade c
JOIN unidade u ON u.id = c.unidade_id
JOIN produto p ON p.id = c.produto_id;

-- A carga inicial também é registrada como movimentação de ENTRADA (rastreabilidade do saldo)
INSERT INTO movimentacao_estoque (estoque_id, usuario_id, tipo, quantidade, motivo)
SELECT e.id, (SELECT id FROM usuario WHERE email = 'admin@raizes.example'), 'ENTRADA', e.quantidade, 'Carga inicial (seed)'
FROM estoque e
WHERE e.quantidade > 0;
--rollback DELETE FROM movimentacao_estoque;
--rollback DELETE FROM estoque;
