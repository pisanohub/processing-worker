package br.com.fiap.soat15.processingworker.adapter.out;

import br.com.fiap.soat15.processingworker.application.port.ArmazenamentoDeVideos;
import io.minio.GetObjectArgs;
import io.minio.MinioClient;
import io.minio.UploadObjectArgs;
import io.minio.errors.MinioException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;

public record ArmazenamentoMinio(MinioClient cliente, String entrada, String saida)
        implements ArmazenamentoDeVideos {
    @Override
    public void baixarVideo(String chave, Path destino) throws IOException {
        var pedido = GetObjectArgs.builder().bucket(entrada).object(chave).build();
        try (var dados = cliente.getObject(pedido)) {
            Files.copy(dados, destino);
        } catch (MinioException | GeneralSecurityException e) {
            throw new IOException("Falha ao baixar vídeo do MinIO", e);
        }
    }

    @Override
    public void enviarZip(String chave, Path arquivo) throws IOException {
        try {
            cliente.uploadObject(UploadObjectArgs.builder().bucket(saida).object(chave)
                    .filename(arquivo.toString()).contentType("application/zip").build());
        } catch (MinioException | GeneralSecurityException e) {
            throw new IOException("Falha ao enviar ZIP ao MinIO", e);
        }
    }
}
