package it.unicam.hackhub.model.dto.requestdto;

import it.unicam.hackhub.model.enums.RankingPolicy;
import it.unicam.hackhub.model.valueobjs.Period;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.List;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class CreateHackathonDTO {
    @NotBlank @Size(max = 160) private String name;
    @NotBlank @Size(max = 100) private String type;
    @NotBlank @Size(max = 2000) private String regulation;
    private boolean online;
    @Size(max = 200) private String location;
    @NotBlank @Size(max = 100) private String delivery;
    @NotNull @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) private BigDecimal prize;
    @Positive private int maxTeamSize;
    @NotNull @Valid private Period subscriptionDates;
    @NotNull @Valid private Period dates;
    @NotBlank @Email @Size(max = 254) private String judgeEmail;
    private List<String> mentorEmails;
    @NotNull private RankingPolicy rankingPolicy;
}