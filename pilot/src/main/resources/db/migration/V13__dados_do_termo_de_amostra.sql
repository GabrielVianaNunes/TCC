-- termo_anexo (V1) passa a guardar o caminho do arquivo no servidor.
ALTER TABLE amostras ADD COLUMN termo_anexo_nome varchar(255);
ALTER TABLE amostras ADD COLUMN termo_anexo_obs  varchar(255);
ALTER TABLE amostras ADD COLUMN termo_anexo_data date;
