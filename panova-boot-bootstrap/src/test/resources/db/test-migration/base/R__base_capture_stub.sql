CREATE TABLE IF NOT EXISTS log_capture_marker
(
    marker_name VARCHAR(64) NOT NULL PRIMARY KEY
);

MERGE INTO log_capture_marker (marker_name) KEY (marker_name) VALUES ('base_only_capture');
