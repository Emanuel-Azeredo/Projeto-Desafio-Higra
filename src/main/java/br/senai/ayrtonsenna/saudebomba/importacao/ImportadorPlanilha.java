package br.senai.ayrtonsenna.saudebomba.importacao;

import br.senai.ayrtonsenna.saudebomba.dominio.EventoFalha;
import br.senai.ayrtonsenna.saudebomba.dominio.Leitura;
import br.senai.ayrtonsenna.saudebomba.dominio.Sinal;
import org.apache.poi.openxml4j.exceptions.OpenXML4JException;
import org.apache.poi.openxml4j.opc.OPCPackage;
import org.apache.poi.openxml4j.opc.PackageAccess;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.util.CellReference;
import org.apache.poi.util.XMLHelper;
import org.apache.poi.xssf.eventusermodel.ReadOnlySharedStringsTable;
import org.apache.poi.xssf.eventusermodel.XSSFReader;
import org.apache.poi.xssf.eventusermodel.XSSFSheetXMLHandler;
import org.apache.poi.xssf.model.StylesTable;
import org.apache.poi.xssf.usermodel.XSSFComment;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.XMLReader;

import javax.xml.parsers.ParserConfigurationException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.text.Normalizer;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * INFRAESTRUTURA – lê a planilha da HIGRA em Excel (.xlsx) ou CSV e devolve as leituras e os eventos.
 * Para entender o sistema, basta saber o que esta classe entrega; o "como" usa a biblioteca Apache POI.
 *
 * - Excel: leituras da aba "Relatório Operacional" (ou da primeira aba) e eventos da aba "Eventos".
 *   Qualquer outra aba (por exemplo "Gabarito") é ignorada e nunca é lida.
 * - CSV: só as leituras. Aceita ";", "," ou tabulação, vírgula ou ponto decimal, UTF-8 ou Windows-1252.
 *
 * Decisão técnica: a planilha do desafio tem 43 mil linhas e 39 colunas (73 MB de XML).
 * O modo comum do Apache POI (XSSFWorkbook) carregaria tudo na memória; aqui o Excel é lido
 * em fluxo (SAX), linha por linha.
 */
public class ImportadorPlanilha {

    /** O que foi lido do arquivo. {@code avisos} são observações para quem importou. */
    public record Dados(List<Leitura> leituras, List<EventoFalha> eventos, List<String> avisos) {
    }

    /** Problema no arquivo enviado. A mensagem é mostrada na tela. */
    public static class ErroImportacao extends RuntimeException {
        private static final long serialVersionUID = 1L;

        public ErroImportacao(String mensagem) {
            super(mensagem);
        }
    }

    private static final List<DateTimeFormatter> FORMATOS_DATA = List.of(
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"),
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss"),
            DateTimeFormatter.ofPattern("d/M/yyyy H:mm"),
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"),
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
            DateTimeFormatter.ISO_LOCAL_DATE_TIME);

    public Dados ler(String nomeArquivo, InputStream conteudo) throws IOException {
        String nome = nomeArquivo == null ? "" : nomeArquivo.toLowerCase();
        if (nome.endsWith(".xlsx") || nome.endsWith(".xlsm")) {
            return lerExcel(nomeArquivo, conteudo);
        }
        if (nome.endsWith(".csv") || nome.endsWith(".txt")) {
            return lerCsv(nomeArquivo, conteudo);
        }
        throw new ErroImportacao("Formato não aceito. Envie um arquivo .xlsx ou .csv.");
    }

    // ===================== CSV =====================

    private Dados lerCsv(String nomeArquivo, InputStream conteudo) throws IOException {
        String[] linhas = decodificar(conteudo.readAllBytes()).split("\\r?\\n");
        if (linhas.length < 2) {
            throw new ErroImportacao("O arquivo está vazio ou só tem o cabeçalho.");
        }
        char separador = descobrirSeparador(linhas[0]);
        ConversorLinhas conversor = new ConversorLinhas(semExtensao(nomeArquivo));
        for (int i = 0; i < linhas.length; i++) {
            if (!linhas[i].isBlank()) {
                conversor.accept(dividir(linhas[i], separador));
            }
        }
        return conversor.concluir(List.of());
    }

    /** Tenta UTF-8; se o arquivo não for UTF-8 válido, usa Windows-1252 (padrão do Excel em português). */
    private static String decodificar(byte[] bytes) {
        try {
            String texto = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
            return texto.startsWith("﻿") ? texto.substring(1) : texto;
        } catch (CharacterCodingException e) {
            return new String(bytes, Charset.forName("windows-1252"));
        }
    }

    private static char descobrirSeparador(String cabecalho) {
        long pontoVirgula = cabecalho.chars().filter(c -> c == ';').count();
        long tabulacao = cabecalho.chars().filter(c -> c == '\t').count();
        long virgula = cabecalho.chars().filter(c -> c == ',').count();
        if (pontoVirgula > 0 && pontoVirgula >= tabulacao && pontoVirgula >= virgula) {
            return ';';
        }
        return tabulacao > 0 && tabulacao >= virgula ? '\t' : ',';
    }

    /** Divide uma linha respeitando aspas ("valor; com separador"). */
    private static List<String> dividir(String linha, char separador) {
        List<String> celulas = new ArrayList<>();
        StringBuilder atual = new StringBuilder();
        boolean entreAspas = false;
        for (int i = 0; i < linha.length(); i++) {
            char c = linha.charAt(i);
            if (c == '"' && entreAspas && i + 1 < linha.length() && linha.charAt(i + 1) == '"') {
                atual.append('"');
                i++;
            } else if (c == '"') {
                entreAspas = !entreAspas;
            } else if (c == separador && !entreAspas) {
                celulas.add(atual.toString());
                atual.setLength(0);
            } else {
                atual.append(c);
            }
        }
        celulas.add(atual.toString());
        return celulas;
    }

    // ===================== Excel =====================

    private Dados lerExcel(String nomeArquivo, InputStream conteudo) throws IOException {
        // O POI lê muito melhor a partir de um arquivo do que de um fluxo: copiamos para um arquivo temporário.
        Path temporario = Files.createTempFile("saude-bomba-", ".xlsx");
        try {
            Files.copy(conteudo, temporario, StandardCopyOption.REPLACE_EXISTING);
            try (OPCPackage pacote = OPCPackage.open(temporario.toFile(), PackageAccess.READ)) {
                XSSFReader leitor = new XSSFReader(pacote);
                List<String> abas = nomesDasAbas(leitor);
                String abaLeituras = abas.stream().filter(a -> normalizar(a).equals("relatorio operacional"))
                        .findFirst().orElse(abas.isEmpty() ? null : abas.get(0));
                if (abaLeituras == null) {
                    throw new ErroImportacao("A planilha não tem nenhuma aba.");
                }
                ConversorLinhas conversor = new ConversorLinhas(semExtensao(nomeArquivo));
                List<List<String>> linhasEventos = new ArrayList<>();
                ReadOnlySharedStringsTable textos = new ReadOnlySharedStringsTable(pacote);
                StylesTable estilos = leitor.getStylesTable();

                XSSFReader.SheetIterator iterador = (XSSFReader.SheetIterator) leitor.getSheetsData();
                while (iterador.hasNext()) {
                    try (InputStream aba = iterador.next()) {
                        String nome = iterador.getSheetName();
                        if (nome.equals(abaLeituras)) {
                            lerAba(aba, textos, estilos, conversor);
                        } else if (normalizar(nome).equals("eventos")) {
                            lerAba(aba, textos, estilos, linhasEventos::add);
                        }
                    }
                }
                return conversor.concluir(linhasEventos);
            }
        } catch (OpenXML4JException | SAXException | ParserConfigurationException e) {
            throw new ErroImportacao("Não foi possível ler o arquivo Excel. Confira se é um .xlsx válido.");
        } finally {
            Files.deleteIfExists(temporario);
        }
    }

    private static List<String> nomesDasAbas(XSSFReader leitor) throws IOException, OpenXML4JException {
        List<String> nomes = new ArrayList<>();
        XSSFReader.SheetIterator iterador = (XSSFReader.SheetIterator) leitor.getSheetsData();
        while (iterador.hasNext()) {
            iterador.next().close();
            nomes.add(iterador.getSheetName());
        }
        return nomes;
    }

    /** Lê uma aba linha por linha e entrega cada linha (lista de textos) para {@code aoLerLinha}. */
    private static void lerAba(InputStream aba, ReadOnlySharedStringsTable textos, StylesTable estilos,
                               Consumer<List<String>> aoLerLinha)
            throws IOException, SAXException, ParserConfigurationException {
        XSSFSheetXMLHandler.SheetContentsHandler coletor = new XSSFSheetXMLHandler.SheetContentsHandler() {
            private List<String> celulas = new ArrayList<>();

            @Override
            public void startRow(int linha) {
                celulas = new ArrayList<>();
            }

            @Override
            public void endRow(int linha) {
                aoLerLinha.accept(celulas);
            }

            @Override
            public void cell(String referencia, String valor, XSSFComment comentario) {
                int coluna = new CellReference(referencia).getCol();
                while (celulas.size() <= coluna) {
                    celulas.add("");
                }
                celulas.set(coluna, valor == null ? "" : valor);
            }
        };
        XMLReader analisador = XMLHelper.newXMLReader();
        analisador.setContentHandler(new XSSFSheetXMLHandler(estilos, textos, coletor, new FormatadorCelulas(), false));
        analisador.parse(new InputSource(aba));
    }

    /**
     * Formata números sempre com ponto decimal (sem depender do idioma do computador)
     * e datas sempre como "aaaa-MM-dd HH:mm:ss".
     */
    private static final class FormatadorCelulas extends DataFormatter {

        private static final DateTimeFormatter FORMATO = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

        private FormatadorCelulas() {
            super(Locale.US);
        }

        @Override
        public String formatRawCellContents(double valor, int indiceFormato, String formato) {
            return formatRawCellContents(valor, indiceFormato, formato, false);
        }

        @Override
        public String formatRawCellContents(double valor, int indiceFormato, String formato, boolean data1904) {
            if (DateUtil.isADateFormat(indiceFormato, formato) && DateUtil.isValidExcelDate(valor)) {
                return DateUtil.getLocalDateTime(valor, data1904, true).format(FORMATO);
            }
            return Double.toString(valor).replaceAll("\\.0$", "");
        }
    }

    // ===================== Conversão das linhas (CSV e Excel) =====================

    /**
     * Recebe as linhas da aba de leituras (a primeira é o cabeçalho) e cria as {@link Leitura}s.
     * É o mesmo para CSV e Excel, para os dois entenderem as colunas do mesmo jeito.
     */
    private static final class ConversorLinhas implements Consumer<List<String>> {

        private final String maquinaPadrao;
        private final List<Leitura> leituras = new ArrayList<>();
        private final Set<String> vistas = new HashSet<>();
        private final List<String> avisos = new ArrayList<>();
        private int numeroLinha;
        private int repetidas;
        private int colunaData = -1;
        private int colunaMaquina = -1;
        private int colunaAlarme = -1;
        private Map<Sinal, Integer> colunasSinais;

        private ConversorLinhas(String maquinaPadrao) {
            this.maquinaPadrao = maquinaPadrao;
        }

        @Override
        public void accept(List<String> celulas) {
            numeroLinha++;
            if (colunasSinais == null) {
                lerCabecalho(celulas);
                return;
            }
            String textoData = celula(celulas, colunaData);
            if (textoData.isBlank()) {
                return;
            }
            LocalDateTime dataHora = data(textoData, "Linha " + numeroLinha);
            String maquina = celula(celulas, colunaMaquina).isBlank() ? maquinaPadrao : celula(celulas, colunaMaquina);
            Map<Sinal, Double> valores = new EnumMap<>(Sinal.class);
            colunasSinais.forEach((sinal, coluna) -> {
                String texto = celula(celulas, coluna);
                if (!texto.isBlank()) {
                    valores.put(sinal, numero(texto, "Linha " + numeroLinha + ", coluna " + sinal.coluna()));
                }
            });
            String alarme = celula(celulas, colunaAlarme);
            if (vistas.add(maquina + "|" + dataHora.withSecond(0))) {
                leituras.add(new Leitura(maquina, dataHora, valores, alarme.equals("1") || alarme.equals("1.0")));
            } else {
                repetidas++;
            }
        }

        private void lerCabecalho(List<String> cabecalho) {
            colunasSinais = new EnumMap<>(Sinal.class);
            for (int i = 0; i < cabecalho.size(); i++) {
                String nome = normalizar(cabecalho.get(i));
                if (nome.equals("data") || nome.equals("data/hora")) {
                    colunaData = i;
                } else if (nome.equals("maquina")) {
                    colunaMaquina = i;
                } else if (nome.equals("alarme")) {
                    colunaAlarme = i;
                } else {
                    Sinal sinal = Sinal.porCabecalho(cabecalho.get(i));
                    if (sinal != null) {
                        colunasSinais.putIfAbsent(sinal, i);
                    }
                }
            }
            if (colunaData < 0) {
                throw new ErroImportacao("A planilha não tem a coluna \"Data\".");
            }
            for (Sinal obrigatorio : List.of(Sinal.ROTACAO, Sinal.CORRENTE_MEDIA, Sinal.VAZAO)) {
                if (!colunasSinais.containsKey(obrigatorio)) {
                    throw new ErroImportacao("A planilha não tem a coluna obrigatória \"" + obrigatorio.coluna() + "\".");
                }
            }
        }

        private Dados concluir(List<List<String>> linhasEventos) {
            if (leituras.isEmpty()) {
                throw new ErroImportacao("Nenhuma leitura encontrada no arquivo.");
            }
            if (repetidas > 0) {
                avisos.add(repetidas + " linha(s) repetida(s) no mesmo minuto foram ignoradas.");
            }
            List<EventoFalha> eventos = new ArrayList<>();
            if (!linhasEventos.isEmpty()) {
                eventos.addAll(eventos(linhasEventos, leituras.get(0).getMaquina()));
            }
            return new Dados(leituras, eventos, avisos);
        }
    }

    /** Aba "Eventos": Evento, Início, Fim, Tipo, Alarme disparou em. */
    private static List<EventoFalha> eventos(List<List<String>> linhas, String maquina) {
        List<String> cabecalho = linhas.get(0);
        int codigo = colunaQueComeca(cabecalho, "evento");
        int inicio = colunaQueComeca(cabecalho, "inicio");
        int fim = colunaQueComeca(cabecalho, "fim");
        int tipo = colunaQueComeca(cabecalho, "tipo");
        int alarme = colunaQueComeca(cabecalho, "alarme");
        if (codigo < 0 || inicio < 0 || fim < 0 || alarme < 0) {
            throw new ErroImportacao("A aba \"Eventos\" precisa das colunas Evento, Início, Fim e Alarme disparou em.");
        }
        List<EventoFalha> eventos = new ArrayList<>();
        for (int i = 1; i < linhas.size(); i++) {
            List<String> linha = linhas.get(i);
            // Linhas sem código ou sem data de início são observações de texto abaixo da tabela: ignora.
            if (celula(linha, codigo).isBlank() || celula(linha, inicio).isBlank()) {
                continue;
            }
            String onde = "Aba Eventos, linha " + (i + 1);
            eventos.add(new EventoFalha(maquina, celula(linha, codigo), celula(linha, tipo),
                    data(celula(linha, inicio), onde), data(celula(linha, fim), onde), data(celula(linha, alarme), onde)));
        }
        return eventos;
    }

    // ===================== Utilidades =====================

    private static int colunaQueComeca(List<String> cabecalho, String inicio) {
        for (int i = 0; i < cabecalho.size(); i++) {
            if (normalizar(cabecalho.get(i)).startsWith(inicio)) {
                return i;
            }
        }
        return -1;
    }

    private static String celula(List<String> celulas, int indice) {
        if (indice < 0 || indice >= celulas.size() || celulas.get(indice) == null) {
            return "";
        }
        return celulas.get(indice).trim();
    }

    /** Aceita "197.93", "197,93" e "1.234,56". */
    private static double numero(String texto, String onde) {
        String t = texto.trim().replace(" ", "");
        if (t.contains(",") && t.contains(".")) {
            t = t.replace(".", "").replace(",", ".");
        } else {
            t = t.replace(",", ".");
        }
        try {
            return Double.parseDouble(t);
        } catch (NumberFormatException e) {
            throw new ErroImportacao(onde + ": \"" + texto + "\" não é um número.");
        }
    }

    private static LocalDateTime data(String texto, String onde) {
        for (DateTimeFormatter formato : FORMATOS_DATA) {
            try {
                return LocalDateTime.parse(texto.trim(), formato);
            } catch (DateTimeParseException ignorado) {
                // tenta o próximo formato
            }
        }
        throw new ErroImportacao(onde + ": data \"" + texto + "\" não reconhecida. Use dd/MM/aaaa HH:mm.");
    }

    /** Tira acentos, espaços das pontas e deixa em minúsculas: "Máquina " vira "maquina". */
    private static String normalizar(String texto) {
        if (texto == null) {
            return "";
        }
        return Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "").trim().toLowerCase();
    }

    private static String semExtensao(String nomeArquivo) {
        if (nomeArquivo == null || nomeArquivo.isBlank()) {
            return "bomba";
        }
        int ponto = nomeArquivo.lastIndexOf('.');
        return ponto > 0 ? nomeArquivo.substring(0, ponto) : nomeArquivo;
    }
}
