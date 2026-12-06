package com.example.booking_api.dto.venue;

import com.example.booking_api.entity.PricingRule;
import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalTime;

/**
 * Một khung giờ vàng của venue: trong [startTime, endTime) mọi sân con tính giá pricePerHour
 * thay cho giá thường của court. Ví dụ {"startTime":"17:00","endTime":"22:00","pricePerHour":200000}.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PricingRuleDto {

    @NotNull(message = "Giờ bắt đầu khung giờ vàng không được để trống")
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm")
    private LocalTime startTime;

    @NotNull(message = "Giờ kết thúc khung giờ vàng không được để trống")
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm")
    private LocalTime endTime;

    @NotNull(message = "Giá giờ vàng không được để trống")
    @DecimalMin(value = "1000", message = "Giá giờ vàng tối thiểu 1.000đ/giờ")
    private BigDecimal pricePerHour;

    public static PricingRuleDto from(PricingRule r) {
        return new PricingRuleDto(r.getStartTime(), r.getEndTime(), r.getPricePerHour());
    }

    public PricingRule toEntity() {
        return new PricingRule(startTime, endTime, pricePerHour);
    }
}
