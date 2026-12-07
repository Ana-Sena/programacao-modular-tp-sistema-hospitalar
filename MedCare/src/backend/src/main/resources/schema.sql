CREATE TABLE IF NOT EXISTS pacientes (
    id VARCHAR(36) PRIMARY KEY,
    nome VARCHAR(160) NOT NULL,
    cpf VARCHAR(11) NOT NULL UNIQUE,
    data_nascimento DATE NOT NULL,
    telefone VARCHAR(40) NOT NULL,
    email VARCHAR(254) NOT NULL,
    endereco_logradouro VARCHAR(160) NOT NULL,
    endereco_numero VARCHAR(30) NOT NULL,
    endereco_complemento VARCHAR(120),
    endereco_bairro VARCHAR(120) NOT NULL,
    endereco_cidade VARCHAR(120) NOT NULL,
    endereco_uf CHAR(2) NOT NULL,
    endereco_cep CHAR(8) NOT NULL
);

CREATE TABLE IF NOT EXISTS quartos (
    id VARCHAR(36) PRIMARY KEY,
    numero VARCHAR(30) NOT NULL UNIQUE,
    andar INTEGER NOT NULL,
    tipo VARCHAR(30) NOT NULL,
    capacidade_maxima INTEGER NOT NULL CHECK (capacidade_maxima > 0)
);

CREATE TABLE IF NOT EXISTS internacoes (
    id VARCHAR(36) PRIMARY KEY,
    paciente_id VARCHAR(36) NOT NULL,
    medico_responsavel_id VARCHAR(80) NOT NULL,
    quarto_id VARCHAR(36) NOT NULL,
    data_entrada DATE NOT NULL,
    data_prevista_alta DATE,
    data_efetiva_alta DATE,
    observacoes CLOB,
    situacao VARCHAR(20) NOT NULL,
    CONSTRAINT fk_internacao_paciente FOREIGN KEY (paciente_id) REFERENCES pacientes(id),
    CONSTRAINT fk_internacao_quarto FOREIGN KEY (quarto_id) REFERENCES quartos(id),
    CONSTRAINT chk_internacao_situacao CHECK (situacao IN ('ATIVA', 'ALTA')),
    CONSTRAINT chk_internacao_datas CHECK (
        (data_prevista_alta IS NULL OR data_prevista_alta >= data_entrada)
        AND (data_efetiva_alta IS NULL OR data_efetiva_alta >= data_entrada)
        AND ((situacao = 'ATIVA' AND data_efetiva_alta IS NULL)
            OR (situacao = 'ALTA' AND data_efetiva_alta IS NOT NULL))
    )
);

CREATE INDEX IF NOT EXISTS idx_internacao_paciente_ativa ON internacoes(paciente_id, situacao);
CREATE INDEX IF NOT EXISTS idx_internacao_quarto_ativa ON internacoes(quarto_id, situacao);

CREATE TABLE IF NOT EXISTS hospital_lock (
    id INTEGER PRIMARY KEY
);
MERGE INTO hospital_lock (id) KEY (id) VALUES (1);
