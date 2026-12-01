-- Courses allowed to write in a category (plan phase-2 door 3). No row for a category means it is open to everyone.
-- `course_id` has no foreign key: courses belong to the profile module (AD-021).
CREATE TABLE category_course (
    category_id uuid NOT NULL REFERENCES category (id),
    course_id   uuid NOT NULL,
    PRIMARY KEY (category_id, course_id)
);
