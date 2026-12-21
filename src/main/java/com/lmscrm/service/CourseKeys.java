package com.lmscrm.service;

import com.lmscrm.domain.Course;
import com.lmscrm.domain.Teacher;
import com.lmscrm.repository.CourseRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Course keys: a password on a course that lets a teacher unlock it for editing. Keys are stored only as a hash
 * (the same encoder as sign-in passwords), so nobody can read a key back; it can only be checked or replaced.
 */
@Service
public class CourseKeys {

    public static final int MIN_LENGTH = 6;

    private final PasswordEncoder encoder;
    private final CourseRepository courses;

    public CourseKeys(PasswordEncoder encoder, CourseRepository courses) {
        this.encoder = encoder;
        this.courses = courses;
    }

    /** Checks a new key; returns an error message, or null when it can be used. */
    public static String validate(String key) {
        if (key == null || key.isBlank()) return null;
        return key.trim().length() < MIN_LENGTH ? "The course key must be at least " + MIN_LENGTH + " characters." : null;
    }

    /** Sets (or replaces) the key when one is given. Teachers who already unlocked the course keep access. */
    public void apply(Course c, String newKey, boolean remove) {
        if (remove) c.setAccessKeyHash(null);
        else if (newKey != null && !newKey.isBlank()) c.setAccessKeyHash(encoder.encode(newKey.trim()));
    }

    /** Gives the teacher edit access when the key is right. */
    @Transactional
    public boolean unlock(Course c, Teacher t, String key) {
        if (!c.isLocked() || key == null || key.isBlank() || !encoder.matches(key.trim(), c.getAccessKeyHash())) return false;
        if (!c.canEdit(t)) {
            c.getEditors().add(t);
            courses.save(c);
        }
        return true;
    }

    @Transactional
    public void revoke(Course c, Long teacherId) {
        c.getEditors().removeIf(t -> t.getId().equals(teacherId));
        courses.save(c);
    }
}
