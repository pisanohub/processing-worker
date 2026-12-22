package br.com.fiap.soat15.processingworker.application.port;

import java.io.IOException;
import java.nio.file.Path;

public interface ArmazenamentoDeVideos {
    void baixarVideo(String chave, Path destino) throws IOException;
    void enviarZip(String chave, Path arquivo) throws IOException;
}
