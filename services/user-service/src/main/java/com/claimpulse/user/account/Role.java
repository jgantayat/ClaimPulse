package com.claimpulse.user.account;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "roles")
public class Role {

    /** SMALLINT in SQL → Short in Java. Integer would fail schema validation. */
    @Id
    private Short id;

    /** Stored as the enum's name ('ADMIN'), never its position (0). Positions break when someone reorders the enum. */
    @Enumerated(EnumType.STRING)
    @Column(name = "name", nullable = false, length = 32, unique = true)
    private RoleName name;

    @Column(name = "description", nullable = false)
    private String description;

    protected Role(){
    }

    protected short getId(){
        return id;
    }

    public RoleName getName(){
        return name;
    }

    protected String getDescription(){
        return description;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Role other)) return false;
        return (id != null && id.equals(other.getId()));
    }

    @Override
    public int hashCode() {
        return Role.class.hashCode();
    }

    @Override
    public String toString() {
        return "Role[" + id + ", " + name + "]";
    }
}
