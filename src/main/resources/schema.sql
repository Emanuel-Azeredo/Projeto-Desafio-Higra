-- Tabelas do sistema. Roda sozinho toda vez que o sistema sobe (só cria o que ainda não existe).

-- Uma linha por minuto, como na planilha da HIGRA.
CREATE TABLE IF NOT EXISTS leitura (
    maquina                VARCHAR(100) NOT NULL,
    data_hora              TIMESTAMP    NOT NULL,
    alarme                 BOOLEAN      NOT NULL,
    vazao                  DOUBLE PRECISION,
    corrente_media         DOUBLE PRECISION,
    corrente_r             DOUBLE PRECISION,
    corrente_s             DOUBLE PRECISION,
    corrente_t             DOUBLE PRECISION,
    tensao_r               DOUBLE PRECISION,
    tensao_s               DOUBLE PRECISION,
    tensao_t               DOUBLE PRECISION,
    temperatura_radial     DOUBLE PRECISION,
    temperatura_axial      DOUBLE PRECISION,
    vibracao_axial         DOUBLE PRECISION,
    pressao_recalque       DOUBLE PRECISION,
    rendimento             DOUBLE PRECISION,
    temperatura_estator_r  DOUBLE PRECISION,
    temperatura_estator_s  DOUBLE PRECISION,
    temperatura_estator_t  DOUBLE PRECISION,
    rotacao                DOUBLE PRECISION,
    PRIMARY KEY (maquina, data_hora)
);

-- Falhas reais da aba "Eventos" (só para medir a antecedência dos avisos).
CREATE TABLE IF NOT EXISTS evento (
    maquina  VARCHAR(100) NOT NULL,
    codigo   VARCHAR(20)  NOT NULL,
    tipo     VARCHAR(200),
    inicio   TIMESTAMP    NOT NULL,
    fim      TIMESTAMP    NOT NULL,
    alarme   TIMESTAMP    NOT NULL
);

-- Histórico das notas: uma linha por hora. detalhe_json guarda as médias e o estado de cada regra.
-- A nota de cada dia é calculada daqui com GROUP BY (veja BancoDeDados.dias).
CREATE TABLE IF NOT EXISTS resultado_hora (
    maquina        VARCHAR(100) NOT NULL,
    inicio         TIMESTAMP    NOT NULL,
    status         VARCHAR(20)  NOT NULL,
    nota           INT,
    regras_ativas  VARCHAR(100),
    mensagem       VARCHAR(1000),
    detalhe_json   CLOB,
    PRIMARY KEY (maquina, inicio)
);

-- Alertas gerados pelas regras.
CREATE TABLE IF NOT EXISTS alerta (
    maquina          VARCHAR(100) NOT NULL,
    codigo_regra     VARCHAR(10)  NOT NULL,
    nome_regra       VARCHAR(100) NOT NULL,
    desconto         INT          NOT NULL,
    mensagem         VARCHAR(500),
    inicio_condicao  TIMESTAMP,
    disparo          TIMESTAMP    NOT NULL,
    encerramento     TIMESTAMP,
    motivo           VARCHAR(1000)
);

-- Sensor travado, falha de comunicação e paradas da bomba.
CREATE TABLE IF NOT EXISTS ocorrencia (
    maquina    VARCHAR(100) NOT NULL,
    tipo       VARCHAR(30)  NOT NULL,
    sinal      VARCHAR(30),
    inicio     TIMESTAMP    NOT NULL,
    fim        TIMESTAMP    NOT NULL,
    descricao  VARCHAR(1000)
);
