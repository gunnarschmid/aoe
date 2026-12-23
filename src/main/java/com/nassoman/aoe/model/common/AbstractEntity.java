package com.nassoman.aoe.model.common;

import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import org.hibernate.Hibernate;

import java.util.Objects;

/**
 * Base class for entities with a database-generated {@code BIGINT AUTO_INCREMENT} id.
 * Equality is based on the id; a transient entity (no id yet) is only equal to itself.
 */
@MappedSuperclass
public abstract class AbstractEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    public Long getId() {
        return id;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || Hibernate.getClass(this) != Hibernate.getClass(o)) {
            return false;
        }
        // getId(), not the field: on a Hibernate proxy the field is not loaded
        return id != null && Objects.equals(id, ((AbstractEntity) o).getId());
    }

    @Override
    public int hashCode() {
        // constant per class, so the hash does not change when the id is assigned on persist
        return Hibernate.getClass(this).hashCode();
    }
}
