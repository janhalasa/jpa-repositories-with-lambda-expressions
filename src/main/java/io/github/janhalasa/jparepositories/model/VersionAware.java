package io.github.janhalasa.jparepositories.model;

/**
 * Interface for entities which can be modified and have a version attribute for optimistic locking.
 */
public interface VersionAware {

    Integer getVersion();
}
