-- Courses (plan phase-2 door 2). A course is never deleted, and `user_profile.course_id` has no foreign key: the id is
-- also read by the content module, so it stays a plain id (AD-021).
CREATE TABLE course (
    id   uuid        PRIMARY KEY,
    name varchar(80) NOT NULL
);

CREATE UNIQUE INDEX course_name_lower_uk ON course (lower(name));

ALTER TABLE user_profile ADD COLUMN course_id uuid;
