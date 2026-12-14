package it.unicam.hackhub.model;

import it.unicam.hackhub.model.valueobjs.Email;
import it.unicam.hackhub.model.valueobjs.Username;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "users")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Embedded
    private Username username;

    @Column(nullable = false, unique = true, length = 254)
    private String email;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String surname;

    public User(String username, String email, String name, String surname) {
        this.username = new Username(username);
        this.email = new Email(email).getValue();
        this.name = name;
        this.surname = surname;
    }
}