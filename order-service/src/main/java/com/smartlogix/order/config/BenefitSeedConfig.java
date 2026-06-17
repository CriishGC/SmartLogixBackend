package com.smartlogix.order.config;

import com.smartlogix.order.domain.Benefit;
import com.smartlogix.order.repository.BenefitRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class BenefitSeedConfig {

    @Bean
    CommandLineRunner seedBenefits(BenefitRepository benefitRepository) {
        return args -> {
            if (benefitRepository.count() > 0) {
                return;
            }

            Benefit envioGratis = new Benefit();
            envioGratis.setName("Envío gratis");
            envioGratis.setDescription("Canjea puntos por envío gratis en tu próxima compra");
            envioGratis.setRequiredPoints(50);
            envioGratis.setActive(true);

            Benefit descuentoCinco = new Benefit();
            descuentoCinco.setName("5% de descuento");
            descuentoCinco.setDescription("Descuento de 5% para una próxima compra");
            descuentoCinco.setRequiredPoints(100);
            descuentoCinco.setActive(true);

            Benefit descuentoDiez = new Benefit();
            descuentoDiez.setName("10% de descuento");
            descuentoDiez.setDescription("Descuento de 10% para una próxima compra");
            descuentoDiez.setRequiredPoints(200);
            descuentoDiez.setActive(true);

            benefitRepository.save(envioGratis);
            benefitRepository.save(descuentoCinco);
            benefitRepository.save(descuentoDiez);
        };
    }
}