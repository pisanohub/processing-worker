package br.com.fiap.soat15.processingworker.application;

import br.com.fiap.soat15.processingworker.application.port.ArmazenamentoDeVideos;
import br.com.fiap.soat15.processingworker.application.port.EntradaInvalidaException;
import br.com.fiap.soat15.processingworker.domain.Processamento;
import br.com.fiap.soat15.processingworker.domain.Processamento.Falha;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public record ProcessarVideoArmazenado(ArmazenamentoDeVideos armazenamento, GerarZipDoVideo gerador) {
    public record Resultado(String chaveZip, int quantidade) {}

    public Resultado executar(String origem, String saida) throws IOException, InterruptedException {
        return executar(origem, saida, new Processamento(1));
    }

    public Resultado executar(String origem, String saida, Processamento trabalho)
            throws IOException, InterruptedException {
        trabalho.iniciar();
        if (origem == null || origem.isBlank() || saida == null || saida.isBlank() || origem.equals(saida)) {
            trabalho.falhar(Falha.PERMANENTE);
            throw new IllegalArgumentException("Informe chaves de entrada e saída distintas");
        }
        boolean envioIniciado = false;
        Resultado resultado = null;
        try (var temporarios = new Trabalho(Files.createTempDirectory("fiapx-"))) {
            // A chave remota nunca é usada como caminho local.
            var video = temporarios.pasta().resolve("entrada");
            armazenamento.baixarVideo(origem, video);
            var zip = gerador.executar(video, temporarios.pasta());
            envioIniciado = true;
            armazenamento.enviarZip(saida, zip.arquivo());
            resultado = new Resultado(saida, zip.quantidade());
        } catch (InterruptedException e) {
            trabalho.falhar(Falha.TRANSITORIA);
            throw e;
        } catch (IOException | RuntimeException e) {
            if (resultado == null) {
                trabalho.falhar(envioIniciado ? Falha.ENVIO_INCERTO : classificar(e));
                throw e;
            }
            // Falha na limpeza após envio confirmado não deve provocar outro upload.
            System.getLogger(getClass().getName()).log(System.Logger.Level.WARNING,
                    "ZIP enviado, mas a limpeza local falhou", e);
        }
        trabalho.concluir();
        return resultado;
    }

    private static Falha classificar(Exception erro) {
        if (erro instanceof EntradaInvalidaException) return Falha.PERMANENTE;
        for (Throwable causa = erro; causa != null; causa = causa.getCause()) {
            if (causa instanceof SocketException || causa instanceof SocketTimeoutException) {
                return Falha.TRANSITORIA;
            }
        }
        return Falha.TECNICA;
    }

    private record Trabalho(Path pasta) implements AutoCloseable {
        @Override
        public void close() throws IOException {
            try (var arquivos = Files.list(pasta)) {
                for (var arquivo : arquivos.toList()) {
                    Files.deleteIfExists(arquivo);
                }
            }
            Files.delete(pasta);
        }
    }
}
