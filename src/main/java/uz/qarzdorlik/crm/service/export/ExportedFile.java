package uz.qarzdorlik.crm.service.export;

public record ExportedFile(
        String filename,
        String contentType,
        byte[] bytes
) {
}
