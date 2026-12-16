-- Scanners 3D passam a ser salvos como uma categoria de máquina, reaproveitando
-- sessões, manutenções e agendamentos. O que já existe é CMM.
ALTER TABLE maquinas ADD COLUMN categoria varchar(20) NOT NULL DEFAULT 'CMM';

-- Onde o equipamento foi usado ("Laboratório" ou "Em Campo"); só os scanners preenchem.
ALTER TABLE sessoes_maquina ADD COLUMN local varchar(20);
