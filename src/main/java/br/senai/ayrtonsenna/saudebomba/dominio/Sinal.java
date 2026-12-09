package br.senai.ayrtonsenna.saudebomba.dominio;

/**
 * Sinais que a bomba mede. Cada um guarda o nome da coluna na planilha (sem a unidade),
 * o nome para a tela e a unidade.
 *
 * O nome em minúsculas (ex.: CORRENTE_MEDIA → corrente_media) é o nome da coluna no banco.
 * Se acrescentar um sinal aqui, acrescente a coluna também no schema.sql.
 */
public enum Sinal {

    VAZAO("Vazao", "Vazão", "m³/h"),
    CORRENTE_MEDIA("CorrenteMedia", "Corrente média", "A"),
    CORRENTE_R("CorrenteR", "Corrente fase R", "A"),
    CORRENTE_S("CorrenteS", "Corrente fase S", "A"),
    CORRENTE_T("CorrenteT", "Corrente fase T", "A"),
    TENSAO_R("TensaoR", "Tensão fase R", "V"),
    TENSAO_S("TensaoS", "Tensão fase S", "V"),
    TENSAO_T("TensaoT", "Tensão fase T", "V"),
    TEMPERATURA_RADIAL("TemperaturaRadial", "Temperatura do mancal radial", "°C"),
    TEMPERATURA_AXIAL("TemperaturaAxial", "Temperatura do mancal axial", "°C"),
    VIBRACAO_AXIAL("VibracaoAxial", "Vibração axial", "mm/s"),
    PRESSAO_RECALQUE("PressaoRecalque", "Pressão de recalque", "mca"),
    RENDIMENTO("Rendimento", "Rendimento", "%"),
    TEMPERATURA_ESTATOR_R("TemperaturaEstatorFaseR", "Temperatura do estator R", "°C"),
    TEMPERATURA_ESTATOR_S("TemperaturaEstatorFaseS", "Temperatura do estator S", "°C"),
    TEMPERATURA_ESTATOR_T("TemperaturaEstatorFaseT", "Temperatura do estator T", "°C"),
    ROTACAO("Rotacao", "Rotação", "rpm");

    private final String coluna;
    private final String nome;
    private final String unidade;

    Sinal(String coluna, String nome, String unidade) {
        this.coluna = coluna;
        this.nome = nome;
        this.unidade = unidade;
    }

    public String coluna() {
        return coluna;
    }

    public String nome() {
        return nome;
    }

    public String unidade() {
        return unidade;
    }

    /** Nome da coluna no banco de dados. */
    public String colunaBanco() {
        return name().toLowerCase();
    }

    /**
     * Encontra o sinal pelo cabeçalho da planilha: aceita "Vazao (m³/h)" ou "Vazao".
     * A comparação é exata, então "VazaoAdutora" não é confundida com "Vazao".
     *
     * @return o sinal, ou {@code null} se o cabeçalho não for de um sinal conhecido
     */
    public static Sinal porCabecalho(String cabecalho) {
        if (cabecalho == null) {
            return null;
        }
        String nome = cabecalho.trim();
        int parenteses = nome.indexOf(" (");
        if (parenteses >= 0) {
            nome = nome.substring(0, parenteses).trim();
        }
        for (Sinal sinal : values()) {
            if (sinal.coluna.equalsIgnoreCase(nome)) {
                return sinal;
            }
        }
        return null;
    }
}
