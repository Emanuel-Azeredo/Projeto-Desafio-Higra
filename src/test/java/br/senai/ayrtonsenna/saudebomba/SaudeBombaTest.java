package br.senai.ayrtonsenna.saudebomba;

import br.senai.ayrtonsenna.saudebomba.dominio.Alerta;
import br.senai.ayrtonsenna.saudebomba.dominio.EventoFalha;
import br.senai.ayrtonsenna.saudebomba.dominio.HoraAnalisada;
import br.senai.ayrtonsenna.saudebomba.dominio.Leitura;
import br.senai.ayrtonsenna.saudebomba.dominio.Ocorrencia;
import br.senai.ayrtonsenna.saudebomba.dominio.Sinal;
import br.senai.ayrtonsenna.saudebomba.importacao.ImportadorPlanilha;
import br.senai.ayrtonsenna.saudebomba.regras.MotorDeRegras;
import br.senai.ayrtonsenna.saudebomba.regras.Regra;
import br.senai.ayrtonsenna.saudebomba.regras.RegraAbaixoDoNormal;
import br.senai.ayrtonsenna.saudebomba.regras.RegraAcimaDoNormal;
import br.senai.ayrtonsenna.saudebomba.regras.RegraFuncionamentoNormal;
import br.senai.ayrtonsenna.saudebomba.regras.RegraVariacaoCritica;
import br.senai.ayrtonsenna.saudebomba.tratamentos.Tratamentos;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.Charset;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Testes de cenário: regras, persistência, nota, tratamentos, confronto e importação.
 * Não sobem o servidor, então rodam em menos de um segundo.
 */
class SaudeBombaTest {

    private static final String BOMBA = "bomba_teste";
    private static final LocalDateTime INICIO = LocalDateTime.of(2026, 6, 1, 0, 0);

    // ===================== Atalhos para montar os cenários =====================

    private List<Regra> regrasDaTurma() {
        List<Regra> regras = new ArrayList<>();
        regras.add(new RegraFuncionamentoNormal(300, 400, 200, 230, 1));
        regras.add(new RegraAcimaDoNormal(400, 230, 2, 15, 6));
        regras.add(new RegraAbaixoDoNormal(300, 200, 2, 15, 6));
        regras.add(new RegraVariacaoCritica(294, 408, 196, 234.6, 1, 10, 6));
        return regras;
    }

    private Tratamentos tratamentos() {
        return new Tratamentos(30, 3, 10, 10);
    }

    /** Uma hora com a bomba operando, com a corrente e a vazão informadas. */
    private HoraAnalisada hora(int numero, double corrente, double vazao) {
        Map<Sinal, Double> medias = new HashMap<>();
        medias.put(Sinal.CORRENTE_MEDIA, corrente);
        medias.put(Sinal.VAZAO, vazao);
        return new HoraAnalisada(INICIO.plusHours(numero), HoraAnalisada.Status.OPERANDO, 60, 60, medias, new ArrayList<>());
    }

    private HoraAnalisada horaComSinalTravado(int numero, double corrente, double vazao, Sinal travado) {
        Map<Sinal, Double> medias = new HashMap<>();
        medias.put(Sinal.CORRENTE_MEDIA, corrente);
        medias.put(Sinal.VAZAO, vazao);
        List<Sinal> travados = new ArrayList<>();
        travados.add(travado);
        return new HoraAnalisada(INICIO.plusHours(numero), HoraAnalisada.Status.OPERANDO, 60, 60, medias, travados);
    }

    private HoraAnalisada horaParada(int numero, HoraAnalisada.Status status) {
        return new HoraAnalisada(INICIO.plusHours(numero), status, 0, 0, new HashMap<>(), new ArrayList<>());
    }

    /** Uma leitura por minuto. A corrente e a vazão oscilam um pouco, como num sensor de verdade. */
    private List<Leitura> minutos(LocalDateTime inicio, int quantidade, double corrente, double vazao, double rotacao) {
        List<Leitura> leituras = new ArrayList<>();
        for (int i = 0; i < quantidade; i++) {
            double ruido = 0;
            if (rotacao > 0) {
                ruido = (i % 5) * 0.1;
            }
            Map<Sinal, Double> valores = new HashMap<>();
            valores.put(Sinal.CORRENTE_MEDIA, corrente + ruido);
            valores.put(Sinal.VAZAO, vazao + ruido);
            valores.put(Sinal.ROTACAO, rotacao);
            leituras.add(new Leitura(BOMBA, inicio.plusMinutes(i), valores, false));
        }
        return leituras;
    }

    // ===================== Regras R1 a R4 =====================

    @Test
    @DisplayName("R1: 300 A e 400 A ainda contam como normal (limites incluídos)")
    void r1LimitesIncluidos() {
        Regra r1 = regrasDaTurma().get(0);
        assertEquals(Regra.Resultado.SIM, r1.avaliar(hora(0, 300, 210)));
        assertEquals(Regra.Resultado.SIM, r1.avaliar(hora(0, 400, 210)));
        assertEquals(Regra.Resultado.NAO, r1.avaliar(hora(0, 400.1, 210)));
    }

    @Test
    @DisplayName("R2: basta corrente OU vazão acima, mesmo com o outro sinal travado")
    void r2ComSinalTravado() {
        Regra r2 = regrasDaTurma().get(1);
        assertEquals(Regra.Resultado.SIM, r2.avaliar(horaComSinalTravado(0, 450, 210, Sinal.VAZAO)));
        assertEquals(Regra.Resultado.SEM_DADO, r2.avaliar(horaComSinalTravado(0, 350, 250, Sinal.VAZAO)));
    }

    @Test
    @DisplayName("Os valores da hora aparecem em texto para o operador")
    void descreverValores() {
        Regra r2 = regrasDaTurma().get(1);
        assertEquals("Corrente média 412,3 A · Vazão 240 m³/h", r2.descreverValores(hora(0, 412.34, 240)));
    }

    // ===================== Persistência e recuperação =====================

    private MotorDeRegras motorSoComR2() {
        List<Regra> regras = new ArrayList<>();
        regras.add(regrasDaTurma().get(1));
        return new MotorDeRegras(regras);
    }

    @Test
    @DisplayName("R2 não dispara com só 1 hora acima do normal")
    void umaHoraNaoDispara() {
        List<HoraAnalisada> horas = new ArrayList<>(List.of(hora(0, 350, 210), hora(1, 450, 210), hora(2, 350, 210)));
        List<Alerta> alertas = motorSoComR2().aplicar(BOMBA, horas);
        assertTrue(alertas.isEmpty());
    }

    @Test
    @DisplayName("R2 dispara no fim da 2ª hora seguida acima do normal")
    void duasHorasDisparam() {
        List<HoraAnalisada> horas = new ArrayList<>(List.of(hora(0, 350, 210), hora(1, 450, 210), hora(2, 450, 210)));
        List<Alerta> alertas = motorSoComR2().aplicar(BOMBA, horas);
        assertEquals(1, alertas.size());
        assertEquals(INICIO.plusHours(1), alertas.get(0).getInicioCondicao());
        assertEquals(INICIO.plusHours(3), alertas.get(0).getDisparo());
        assertFalse(horas.get(1).getRegras().get(0).isAtiva());
        assertTrue(horas.get(2).getRegras().get(0).isAtiva());
    }

    @Test
    @DisplayName("O alerta só encerra depois de 6 horas seguidas dentro do normal")
    void recuperacao() {
        List<HoraAnalisada> horas = new ArrayList<>(List.of(hora(0, 450, 210), hora(1, 450, 210)));
        for (int i = 2; i <= 7; i++) {
            horas.add(hora(i, 350, 210));
        }
        List<Alerta> alertas = motorSoComR2().aplicar(BOMBA, horas);
        assertTrue(horas.get(6).getRegras().get(0).isAtiva(), "com 5 horas no normal ainda está ativa");
        assertFalse(horas.get(7).getRegras().get(0).isAtiva(), "na 6ª hora no normal encerra");
        assertEquals(INICIO.plusHours(8), alertas.get(0).getEncerramento());
    }

    @Test
    @DisplayName("Uma hora fora do normal no meio da recuperação zera a contagem")
    void recuperacaoInterrompida() {
        List<HoraAnalisada> horas = new ArrayList<>(List.of(hora(0, 450, 210), hora(1, 450, 210)));
        for (int i = 2; i <= 5; i++) {
            horas.add(hora(i, 350, 210));
        }
        horas.add(hora(6, 450, 210));
        for (int i = 7; i <= 11; i++) {
            horas.add(hora(i, 350, 210));
        }
        List<Alerta> alertas = motorSoComR2().aplicar(BOMBA, horas);
        assertTrue(horas.get(11).getRegras().get(0).isAtiva());
        assertEquals(1, alertas.size());
        assertNull(alertas.get(0).getEncerramento());
    }

    @Test
    @DisplayName("Bomba desligada e sem dados não contam para a persistência (nem zeram)")
    void horasSemRegraCongelam() {
        List<HoraAnalisada> horas = new ArrayList<>(List.of(hora(0, 450, 210),
                horaParada(1, HoraAnalisada.Status.DESLIGADA), horaParada(2, HoraAnalisada.Status.SEM_DADOS),
                hora(3, 450, 210)));
        List<Alerta> alertas = motorSoComR2().aplicar(BOMBA, horas);
        assertEquals(1, alertas.size());
        assertEquals(INICIO.plusHours(4), alertas.get(0).getDisparo());
        assertNull(horas.get(1).getNota(), "hora desligada fica sem nota");
    }

    // ===================== Nota de saúde =====================

    @Test
    @DisplayName("Nota = 100 − 15 (R2) − 15 (R3) − 10 (R4) = 60")
    void notaComTodasAsRegras() {
        // corrente alta (R2 e R4) e vazão baixa (R3 e R4) ao mesmo tempo
        List<HoraAnalisada> horas = new ArrayList<>(List.of(hora(0, 450, 150), hora(1, 450, 150)));
        new MotorDeRegras(regrasDaTurma()).aplicar(BOMBA, horas);
        assertEquals(90, horas.get(0).getNota(), "1ª hora: só a R4 (persistência de 1 h)");
        assertEquals(60, horas.get(1).getNota());
        assertEquals(List.of("R2", "R3", "R4"), horas.get(1).getRegrasAtivas());
    }

    @Test
    @DisplayName("A nota nunca fica negativa")
    void notaNaoFicaNegativa() {
        List<Regra> regrasPesadas = new ArrayList<>();
        regrasPesadas.add(new RegraAcimaDoNormal(400, 230, 1, 80, 6));
        regrasPesadas.add(new RegraAbaixoDoNormal(300, 200, 1, 80, 6));
        List<HoraAnalisada> horas = new ArrayList<>(List.of(hora(0, 450, 150)));
        new MotorDeRegras(regrasPesadas).aplicar(BOMBA, horas);
        assertEquals(0, horas.get(0).getNota());
    }

    @Test
    @DisplayName("Cenário completo: leituras minuto a minuto com corrente em 450 A → nota 90 e depois 75")
    void cenarioCompleto() {
        List<Leitura> leituras = minutos(INICIO, 120, 350, 210, 1500);
        leituras.addAll(minutos(INICIO.plusHours(2), 120, 450, 210, 1500));
        List<Ocorrencia> ocorrencias = tratamentos().ocorrencias(leituras);
        List<HoraAnalisada> horas = tratamentos().agruparPorHora(leituras, ocorrencias);
        new MotorDeRegras(regrasDaTurma()).aplicar(BOMBA, horas);
        assertEquals(100, horas.get(1).getNota());
        assertEquals(90, horas.get(2).getNota());
        assertEquals(75, horas.get(3).getNota());
        assertTrue(horas.get(0).getMensagem().startsWith("Bomba em seu funcionamento normal"));
    }

    // ===================== Tratamentos especiais =====================

    /** Corrente variando e vazão sempre igual a 210,0: vazão travada. */
    private List<Leitura> vazaoTravada(int quantidade) {
        List<Leitura> leituras = new ArrayList<>();
        for (int i = 0; i < quantidade; i++) {
            Map<Sinal, Double> valores = new HashMap<>();
            valores.put(Sinal.CORRENTE_MEDIA, 350.0 + (i % 7));
            valores.put(Sinal.VAZAO, 210.0);
            valores.put(Sinal.ROTACAO, 1500.0);
            leituras.add(new Leitura(BOMBA, INICIO.plusMinutes(i), valores, false));
        }
        return leituras;
    }

    @Test
    @DisplayName("Mesmo valor por 3 h com a bomba ligada = sensor travado; por 2 h, não")
    void sensorTravado() {
        List<Ocorrencia> travados = tratamentos().sensoresTravados(vazaoTravada(200));
        assertEquals(1, travados.size());
        assertEquals(Sinal.VAZAO, travados.get(0).getSinal());
        assertTrue(tratamentos().sensoresTravados(vazaoTravada(120)).isEmpty());
    }

    @Test
    @DisplayName("Valores zerados com a bomba parada não são sensor travado")
    void bombaParadaNaoETravado() {
        assertTrue(tratamentos().sensoresTravados(minutos(INICIO, 300, 0, 0, 0)).isEmpty());
    }

    @Test
    @DisplayName("Sinal travado fica fora das regras nas horas afetadas")
    void travadoSaiDasRegras() {
        List<Leitura> leituras = vazaoTravada(200);
        List<HoraAnalisada> horas = tratamentos().agruparPorHora(leituras, tratamentos().ocorrencias(leituras));
        assertTrue(horas.get(0).getSinaisNaoConfiaveis().contains(Sinal.VAZAO));
        assertNull(horas.get(0).mediaConfiavel(Sinal.VAZAO));
    }

    @Test
    @DisplayName("Buraco de 48 min vira falha de comunicação e a hora fica 'Sem dados'")
    void falhaDeComunicacao() {
        List<Leitura> leituras = minutos(INICIO, 60, 350, 210, 1500);
        leituras.addAll(minutos(INICIO.plusMinutes(108), 72, 350, 210, 1500));
        List<Ocorrencia> falhas = tratamentos().falhasDeComunicacao(leituras);
        assertEquals(1, falhas.size());
        assertEquals(INICIO.plusMinutes(60), falhas.get(0).getInicio());
        assertEquals(INICIO.plusMinutes(107), falhas.get(0).getFim());
        List<HoraAnalisada> horas = tratamentos().agruparPorHora(leituras, falhas);
        assertEquals(HoraAnalisada.Status.SEM_DADOS, horas.get(1).getStatus());
    }

    @Test
    @DisplayName("Hora parada fica 'Desligada'; a média usa só as leituras com a bomba ligada")
    void bombaDesligada() {
        List<Leitura> leituras = minutos(INICIO, 60, 0, 0, 0);
        leituras.addAll(minutos(INICIO.plusHours(1), 40, 360, 210, 1500));
        leituras.addAll(minutos(INICIO.plusHours(1).plusMinutes(40), 20, 0, 0, 0));
        List<HoraAnalisada> horas = tratamentos().agruparPorHora(leituras, new ArrayList<>());
        assertEquals(HoraAnalisada.Status.DESLIGADA, horas.get(0).getStatus());
        assertEquals(HoraAnalisada.Status.OPERANDO, horas.get(1).getStatus());
        assertEquals(360.2, horas.get(1).getMedias().get(Sinal.CORRENTE_MEDIA), 0.0001);
        assertEquals(2, tratamentos().paradas(leituras).size());
    }

    // ===================== Confronto com os eventos reais =====================

    @Test
    @DisplayName("Aviso antes do alarme conta; alerta fora de evento é falso")
    void confronto() {
        Alerta dentro = new Alerta(BOMBA, "R2", "Acima", 15, "", INICIO.plusHours(10), INICIO.plusHours(12), null, "");
        Alerta fora = new Alerta(BOMBA, "R3", "Abaixo", 15, "", INICIO.plusHours(1), INICIO.plusHours(3), null, "");
        List<Alerta> alertas = List.of(fora, dentro);
        EventoFalha pego = new EventoFalha(BOMBA, "E1", "Teste", INICIO.plusHours(10), INICIO.plusHours(20), INICIO.plusHours(15));
        EventoFalha perdido = new EventoFalha(BOMBA, "E2", "Teste", INICIO.plusHours(30), INICIO.plusHours(40), INICIO.plusHours(35));
        List<EventoFalha> eventos = List.of(pego, perdido);

        pego.confrontar(alertas);
        perdido.confrontar(alertas);

        assertTrue(pego.isPegoAntesDoAlarme());
        assertEquals(180L, pego.getAntecedenciaMinutos());
        assertFalse(perdido.isPegoAntesDoAlarme());
        assertTrue(fora.isFalso(eventos));
        assertFalse(dentro.isFalso(eventos));
    }

    // ===================== Importação de CSV =====================

    private ImportadorPlanilha.Dados lerCsv(String conteudo, String charset) throws IOException {
        return new ImportadorPlanilha().ler("teste.csv", new ByteArrayInputStream(conteudo.getBytes(Charset.forName(charset))));
    }

    @Test
    @DisplayName("CSV do Excel em português: ponto e vírgula, vírgula decimal e Windows-1252")
    void csvDoExcel() throws IOException {
        String csv = "Data;Máquina;Vazao (m³/h);CorrenteMedia (A);Rotacao (rpm);VazaoAdutora (m³/h);Alarme\n"
                + "01/06/2026 00:00;saaelinhares_01;197,93;301,68;1466,5;275,74;0\n"
                + "01/06/2026 00:01;saaelinhares_01;198,9;296,89;1462,1;282,01;1\n"
                + "01/06/2026 00:01;saaelinhares_01;198,9;296,89;1462,1;282,01;1\n";
        ImportadorPlanilha.Dados dados = lerCsv(csv, "windows-1252");
        assertEquals(2, dados.leituras().size(), "a linha repetida é ignorada");
        assertEquals("saaelinhares_01", dados.leituras().get(0).getMaquina());
        assertEquals(197.93, dados.leituras().get(0).getValor(Sinal.VAZAO), "VazaoAdutora não é confundida com Vazao");
        assertTrue(dados.leituras().get(1).isAlarme());
    }

    @Test
    @DisplayName("CSV com vírgula e ponto decimal; sem coluna Máquina usa o nome do arquivo")
    void csvComVirgula() throws IOException {
        ImportadorPlanilha.Dados dados = lerCsv("Data,Vazao (m³/h),CorrenteMedia (A),Rotacao (rpm)\n2026-06-01 10:00,210.5,350.2,1500\n", "UTF-8");
        assertEquals(350.2, dados.leituras().get(0).getValor(Sinal.CORRENTE_MEDIA));
        assertEquals("teste", dados.leituras().get(0).getMaquina());
    }

    @Test
    @DisplayName("Sem a coluna de rotação a importação é recusada com mensagem clara")
    void faltaColuna() {
        ImportadorPlanilha.ErroImportacao erro = assertThrows(ImportadorPlanilha.ErroImportacao.class,
                () -> lerCsv("Data;Vazao;CorrenteMedia\n01/06/2026 00:00;1;2\n", "UTF-8"));
        assertTrue(erro.getMessage().contains("Rotacao"));
    }
}
