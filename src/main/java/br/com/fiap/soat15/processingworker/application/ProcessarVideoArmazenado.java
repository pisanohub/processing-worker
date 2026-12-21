package br.com.fiap.soat15.processingworker.application;

import br.com.fiap.soat15.processingworker.application.port.ArmazenamentoDeVideos;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public record ProcessarVideoArmazenado(ArmazenamentoDeVideos armazenamento, GerarZipDoVideo gerador) {
    public record Resultado(String chaveZip, int quantidade) {}

    public Resultado executar(String origem, String saida) throws IOException, InterruptedException {
        if (origem == null || origem.isBlank() || saida == null || saida.isBlank() || origem.equals(saida)) {
            throw new IllegalArgumentException("Informe chaves de entrada e saída distintas");
        }
        try (var trabalho = new Trabalho(Files.createTempDirectory("fiapx-"))) {
            // A chave remota nunca é usada como caminho local.
            var video = trabalho.pasta().resolve("entrada");
            armazenamento.baixarVideo(origem, video);
            var zip = gerador.executar(video, trabalho.pasta());
            armazenamento.enviarZip(saida, zip.arquivo());
            return new Resultado(saida, zip.quantidade());
        }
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
