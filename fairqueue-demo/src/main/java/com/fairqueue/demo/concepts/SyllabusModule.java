package com.fairqueue.demo.concepts;

/**
 * Semester III OOP &amp; Java curriculum modules mapped to real FairQueue components.
 */
public enum SyllabusModule {
    MODULE_1("Module 1: Java Fundamentals, Control Structures & Methods"),
    MODULE_2("Module 2: Classes, Objects, Encapsulation & Lifecycle"),
    MODULE_3("Module 3: Inheritance, Polymorphism, Abstract Classes & Interfaces"),
    MODULE_4("Module 4: Exception Handling, Collections & Generics"),
    MODULE_5("Module 5: File I/O, Persistence, Threads, Events & JavaFX GUI");

    private final String title;

    SyllabusModule(String title) {
        this.title = title;
    }

    public String getTitle() {
        return title;
    }

    @Override
    public String toString() {
        return title;
    }
}
