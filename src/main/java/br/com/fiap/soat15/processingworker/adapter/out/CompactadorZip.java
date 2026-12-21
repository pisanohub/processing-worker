package br.com.fiap.soat15.processingworker.adapter.out;

import br.com.fiap.soat15.processingworker.application.port.CompactadorDeFrames;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class CompactadorZip implements CompactadorDeFrames {
    @Override
    public void compactar(List<Path> imagens, Path arquivo) throws IOException {
        try (var zip = new ZipOutputStream(new BufferedOutputStream(Files.newOutputStream(arquivo)))) {
            for (Path imagem : imagens) {
                zip.putNextEntry(new ZipEntry(imagem.getFileName().toString()));
                Files.copy(imagem, zip);
                zip.closeEntry();
            }
        }
    }
}
