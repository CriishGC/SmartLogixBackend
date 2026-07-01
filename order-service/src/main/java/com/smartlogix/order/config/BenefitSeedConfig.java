package com.smartlogix.order.config;

import com.smartlogix.order.domain.Benefit;
import com.smartlogix.order.domain.BenefitType;
import com.smartlogix.order.repository.BenefitRepository;
import java.math.BigDecimal;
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
            envioGratis.setDescription(
                    "El envío se descontará automáticamente en tu próxima compra"
            );
            envioGratis.setRequiredPoints(50);
            envioGratis.setType(BenefitType.FREE_SHIPPING);
            envioGratis.setDiscountValue(BigDecimal.valueOf(100));
            envioGratis.setActive(true);

            Benefit descuentoCinco = new Benefit();
            descuentoCinco.setName("5% de descuento");
            descuentoCinco.setDescription(
                    "Descuento de 5% sobre el subtotal de productos en tu próxima compra"
            );
            descuentoCinco.setRequiredPoints(100);
            descuentoCinco.setType(BenefitType.PERCENTAGE_ORDER);
            descuentoCinco.setDiscountValue(BigDecimal.valueOf(5));
            descuentoCinco.setActive(true);

            Benefit descuentoDiez = new Benefit();
            descuentoDiez.setName("10% de descuento");
            descuentoDiez.setDescription(
                    "Descuento de 10% sobre el subtotal de productos en tu próxima compra"
            );
            descuentoDiez.setRequiredPoints(200);
            descuentoDiez.setType(BenefitType.PERCENTAGE_ORDER);
            descuentoDiez.setDiscountValue(BigDecimal.valueOf(10));
            descuentoDiez.setActive(true);

            benefitRepository.save(envioGratis);
            benefitRepository.save(descuentoCinco);
            benefitRepository.save(descuentoDiez);
        };
    }
}