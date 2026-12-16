-- Certificados e atestados dos usuários passam a usar o módulo Documentos PDF.
ALTER TABLE documento_pdf ADD COLUMN tipo varchar(60);
ALTER TABLE documento_pdf ADD COLUMN data_documento date;
ALTER TABLE documento_pdf ADD COLUMN observacoes varchar(500);

-- Nem todo documento vence (termo, currículo).
ALTER TABLE documento_pdf ALTER COLUMN data_expiracao DROP NOT NULL;
