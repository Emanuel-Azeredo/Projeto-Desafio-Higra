package br.senai.ayrtonsenna.saudebomba;

import br.senai.ayrtonsenna.saudebomba.banco.BancoDeDados;
import br.senai.ayrtonsenna.saudebomba.web.BombaController;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Sobe o sistema inteiro (Spring + banco H2 em memória) e faz uma importação de verdade.
 * Se este teste passar, a configuração, o banco e a API estão ligados corretamente.
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:teste;DB_CLOSE_DELAY=-1")
class SistemaTest {

    @Autowired
    private BombaController api;

    @Autowired
    private BancoDeDados banco;

    @Test
    @DisplayName("Importa um CSV, grava no banco, roda as regras e devolve o histórico")
    void importaEAnalisa() throws IOException {
        DateTimeFormatter formato = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
        StringBuilder csv = new StringBuilder("Data;Máquina;Vazao (m³/h);CorrenteMedia (A);Rotacao (rpm)\n");
        LocalDateTime inicio = LocalDateTime.of(2026, 6, 1, 0, 0);
        for (int i = 0; i < 4 * 60; i++) {
            int corrente = i < 120 ? 350 : 450;
            csv.append(inicio.plusMinutes(i).format(formato)).append(";bomba_csv;210,").append(i % 5)
                    .append(';').append(corrente).append(',').append(i % 5).append(";1500\n");
        }
        MockMultipartFile arquivo = new MockMultipartFile("arquivo", "teste.csv", "text/csv",
                csv.toString().getBytes(StandardCharsets.UTF_8));

        Map<String, Object> resumo = api.importar(arquivo);

        assertEquals(240, resumo.get("leituras"));
        assertEquals(240, banco.leituras("bomba_csv").size());
        assertEquals(1, banco.dias("bomba_csv").size());
        assertEquals(91.3, banco.dias("bomba_csv").get(0).get("media"), "(100 + 100 + 90 + 75) / 4 = 91,25 → 91,3");
        assertEquals(2, banco.alertas("bomba_csv").size());
        assertTrue(api.horas("bomba_csv").contains("\"nota\":75"));
        assertEquals(4, api.regras().size());
    }
}
