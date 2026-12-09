CREATE TABLE cowper (
    id          VARCHAR(16)  NOT NULL,
    name        VARCHAR(128) NOT NULL,
    status      VARCHAR(32)  NOT NULL DEFAULT 'RESERVE',
    description TEXT,
    CONSTRAINT pk_cowper PRIMARY KEY (id),
    CONSTRAINT chk_cowper_status CHECK (status IN (
        'HEATING', 'BLOWING', 'CHANGING', 'ISOLATED', 'RESERVE', 'MAINTENANCE'
    ))
);
