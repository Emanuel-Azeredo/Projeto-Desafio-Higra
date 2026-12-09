package br.senai.ayrtonsenna.saudebomba;

import br.senai.ayrtonsenna.saudebomba.importacao.ImportadorPlanilha;
import br.senai.ayrtonsenna.saudebomba.regras.MotorDeRegras;
import br.senai.ayrtonsenna.saudebomba.regras.RegraAbaixoDoNormal;
import br.senai.ayrtonsenna.saudebomba.regras.RegraAcimaDoNormal;
import br.senai.ayrtonsenna.saudebomba.regras.RegraFuncionamentoNormal;
import br.senai.ayrtonsenna.saudebomba.regras.RegraVariacaoCritica;
import br.senai.ayrtonsenna.saudebomba.tratamentos.Tratamentos;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

import java.util.List;

/**
 * Ponto de partida do sistema (no NetBeans: botão Run / F6). Depois abra http://localhost:8080.
 *
 * Esta classe também monta as regras com os números do application.properties
 * (todas as chaves que começam com "saude.").
 */
@SpringBootApplication
@EnableConfigurationProperties(SaudeBombaApplication.Configuracao.class)
public class SaudeBombaApplication {

    public static void main(String[] args) {
        SpringApplication.run(SaudeBombaApplication.class, args);
    }

    /** Números das regras e dos tratamentos, lidos do application.properties. */
    @ConfigurationProperties(prefix = "saude")
    public record Configuracao(
            double correnteNormalMinima, double correnteNormalMaxima,
            double vazaoNormalMinima, double vazaoNormalMaxima,
            double correnteCriticaMinima, double correnteCriticaMaxima,
            double vazaoCriticaMinima, double vazaoCriticaMaxima,
            int persistenciaR1, int persistenciaR2, int persistenciaR3, int persistenciaR4,
            int descontoR2, int descontoR3, int descontoR4,
            int recuperacaoHoras,
            int minimoLeiturasPorHora, int horasSensorTravado, int minutosFalhaComunicacao,
            int minutosBombaDesligada) {
    }

    /** As regras da turma, montadas com os números do application.properties. */
    @Bean
    public MotorDeRegras motorDeRegras(Configuracao c) {
        return new MotorDeRegras(List.of(
                new RegraFuncionamentoNormal(c.correnteNormalMinima(), c.correnteNormalMaxima(),
                        c.vazaoNormalMinima(), c.vazaoNormalMaxima(), c.persistenciaR1()),
                new RegraAcimaDoNormal(c.correnteNormalMaxima(), c.vazaoNormalMaxima(),
                        c.persistenciaR2(), c.descontoR2(), c.recuperacaoHoras()),
                new RegraAbaixoDoNormal(c.correnteNormalMinima(), c.vazaoNormalMinima(),
                        c.persistenciaR3(), c.descontoR3(), c.recuperacaoHoras()),
                new RegraVariacaoCritica(c.correnteCriticaMinima(), c.correnteCriticaMaxima(),
                        c.vazaoCriticaMinima(), c.vazaoCriticaMaxima(),
                        c.persistenciaR4(), c.descontoR4(), c.recuperacaoHoras())));
    }

    @Bean
    public Tratamentos tratamentos(Configuracao c) {
        return new Tratamentos(c.minimoLeiturasPorHora(), c.horasSensorTravado(),
                c.minutosFalhaComunicacao(), c.minutosBombaDesligada());
    }

    @Bean
    public ImportadorPlanilha importadorPlanilha() {
        return new ImportadorPlanilha();
    }
}
