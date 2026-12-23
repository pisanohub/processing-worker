package br.com.fiap.soat15.processingworker.domain;

import org.junit.jupiter.api.Test;
import static br.com.fiap.soat15.processingworker.domain.Processamento.Estado.*;
import static br.com.fiap.soat15.processingworker.domain.Processamento.Falha.*;
import static org.assertj.core.api.Assertions.*;

class ProcessamentoTest {
    @Test
    void impedeTransicoesInvalidas() {
        assertThatIllegalArgumentException().isThrownBy(() -> new Processamento(0));
        var p = new Processamento(2);
        assertThat(p.estado()).isEqualTo(RECEBIDO);
        assertThatIllegalStateException().isThrownBy(p::concluir);
        p.iniciar();
        assertThat(p.estado()).isEqualTo(PROCESSANDO);
        assertThatIllegalStateException().isThrownBy(p::iniciar);
        p.concluir();
        assertThat(p.estado()).isEqualTo(CONCLUIDO);
        assertThatIllegalStateException().isThrownBy(p::iniciar);
        assertThatIllegalStateException().isThrownBy(() -> p.falhar(TECNICA));
    }

    @Test
    void esgotaLimiteSemPermitirNovaTentativa() {
        var p = new Processamento(2);
        p.iniciar();
        p.falhar(TRANSITORIA);
        assertThat(p.estado()).isEqualTo(AGUARDANDO_RETRY);
        p.iniciar();
        assertThat(p.falha()).isNull();
        p.falhar(TRANSITORIA);
        assertThat(p.estado()).isEqualTo(ERRO);
        assertThat(p.tentativas()).isEqualTo(2);
        assertThatIllegalStateException().isThrownBy(p::iniciar);
    }
}
