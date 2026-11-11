package com.palm.domain.model;

/** PATTERN: Prototype - an object that knows how to create an independent copy of itself. */
public interface Prototype<T> {
    T copy();
}
