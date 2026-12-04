CREATE DATABASE IF NOT EXISTS course_db;
CREATE DATABASE IF NOT EXISTS db_payment;
CREATE DATABASE IF NOT EXISTS media_db;
CREATE DATABASE IF NOT EXISTS ai_db;
CREATE DATABASE IF NOT EXISTS meeting_db;

GRANT ALL PRIVILEGES ON course_db.* TO 'elearning_app'@'%';
GRANT ALL PRIVILEGES ON db_payment.* TO 'elearning_app'@'%';
GRANT ALL PRIVILEGES ON media_db.* TO 'elearning_app'@'%';
GRANT ALL PRIVILEGES ON ai_db.* TO 'elearning_app'@'%';
GRANT ALL PRIVILEGES ON meeting_db.* TO 'elearning_app'@'%';
