package br.com.fiap.soat15.processingworker.domain;

import java.util.Objects;

/** Uma instância por trabalho. O limite inclui a primeira tentativa. */
public final class Processamento {
    public enum Estado { RECEBIDO, PROCESSANDO, AGUARDANDO_RETRY, CONCLUIDO, ERRO, INCERTO }
    public enum Falha { PERMANENTE, TRANSITORIA, ENVIO_INCERTO, TECNICA }

    private final int limite;
    private int tentativas;
    private Estado estado = Estado.RECEBIDO;
    private Falha falha;

    public Processamento(int limite) {
        if (limite < 1) throw new IllegalArgumentException("Limite deve ser positivo");
        this.limite = limite;
    }

    public Estado estado() { return estado; }
    public int tentativas() { return tentativas; }
    public Falha falha() { return falha; }

    public void iniciar() {
        if (estado != Estado.RECEBIDO && estado != Estado.AGUARDANDO_RETRY) {
            throw new IllegalStateException("Não é possível iniciar em " + estado);
        }
        tentativas++;
        falha = null;
        estado = Estado.PROCESSANDO;
    }

    public void concluir() {
        exigirEmExecucao();
        estado = Estado.CONCLUIDO;
    }

    public void falhar(Falha motivo) {
        exigirEmExecucao();
        falha = Objects.requireNonNull(motivo);
        estado = switch (motivo) {
            case TRANSITORIA -> tentativas < limite ? Estado.AGUARDANDO_RETRY : Estado.ERRO;
            case ENVIO_INCERTO -> Estado.INCERTO;
            case PERMANENTE, TECNICA -> Estado.ERRO;
        };
    }

    private void exigirEmExecucao() {
        if (estado != Estado.PROCESSANDO) throw new IllegalStateException("Trabalho não está em execução");
    }
}
