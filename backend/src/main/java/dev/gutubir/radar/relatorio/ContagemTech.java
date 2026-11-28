package dev.gutubir.radar.relatorio;

/**
 * @param vagas      em quantas vagas da semana a tecnologia aparece (obrigatória ou desejável)
 * @param nivel      nível no perfil ("usa", "basico", "estudo") ou null se não tem
 * @param liberaria  quantas vagas Parcial/Fora têm essa tecnologia entre as que faltam
 */
public record ContagemTech(String tecnologia, int vagas, String nivel, int liberaria) {}
