CREATE TABLE users (
    id VARCHAR(36) NOT NULL,
    email VARCHAR(255) NOT NULL,
    password_hash VARCHAR(255),
    name VARCHAR(150) NOT NULL,
    role VARCHAR(50) NOT NULL DEFAULT 'MEMBER',
    avatar VARCHAR(1000),
    auth_provider VARCHAR(30) NOT NULL DEFAULT 'LOCAL',
    firebase_uid VARCHAR(128),
    password_reset_required BOOLEAN NOT NULL DEFAULT FALSE,
    reset_token_hash VARCHAR(255),
    reset_token_expires_at TIMESTAMP NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_users PRIMARY KEY (id),
    CONSTRAINT uk_users_email UNIQUE (email),
    CONSTRAINT uk_users_firebase_uid UNIQUE (firebase_uid)
);

CREATE TABLE products (
    id VARCHAR(36) NOT NULL,
    user_id VARCHAR(36) NOT NULL,
    name VARCHAR(255) NOT NULL,
    sku VARCHAR(100) NOT NULL,
    category VARCHAR(120) NOT NULL DEFAULT 'General',
    current_stock INT NOT NULL DEFAULT 0,
    min_stock INT NOT NULL DEFAULT 0,
    price DECIMAL(12, 2) NOT NULL DEFAULT 0.00,
    status VARCHAR(40) NOT NULL,
    prediction INT NOT NULL DEFAULT 0,
    confidence INT NOT NULL DEFAULT 0,
    trend VARCHAR(40) NOT NULL DEFAULT 'Stable',
    history_json TEXT,
    image VARCHAR(1000),
    last_updated TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_products PRIMARY KEY (id),
    CONSTRAINT fk_products_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT uk_products_user_sku UNIQUE (user_id, sku)
);

CREATE TABLE activities (
    id VARCHAR(36) NOT NULL,
    user_id VARCHAR(36) NOT NULL,
    type VARCHAR(50) NOT NULL,
    title VARCHAR(255) NOT NULL,
    description TEXT NOT NULL,
    severity VARCHAR(30) NOT NULL DEFAULT 'info',
    timestamp TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_activities PRIMARY KEY (id),
    CONSTRAINT fk_activities_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

CREATE TABLE sales (
    id VARCHAR(36) NOT NULL,
    user_id VARCHAR(36) NOT NULL,
    product_id VARCHAR(36) NULL,
    date VARCHAR(50) NOT NULL,
    actual DECIMAL(14, 2) NOT NULL DEFAULT 0.00,
    predicted DECIMAL(14, 2) NOT NULL DEFAULT 0.00,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_sales PRIMARY KEY (id),
    CONSTRAINT fk_sales_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_sales_product FOREIGN KEY (product_id) REFERENCES products (id) ON DELETE SET NULL
);

CREATE TABLE predictions (
    id VARCHAR(36) NOT NULL,
    user_id VARCHAR(36) NOT NULL,
    product_id VARCHAR(36) NULL,
    product_name VARCHAR(255) NOT NULL,
    historical_data_json TEXT NOT NULL,
    predicted_value INT NOT NULL,
    confidence INT NOT NULL,
    suggested_stock INT NOT NULL,
    trend VARCHAR(40) NOT NULL,
    data_source VARCHAR(40) NOT NULL,
    data_quality VARCHAR(40) NOT NULL,
    ai_powered BOOLEAN NOT NULL DEFAULT FALSE,
    ai_summary TEXT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_predictions PRIMARY KEY (id),
    CONSTRAINT fk_predictions_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_predictions_product FOREIGN KEY (product_id) REFERENCES products (id) ON DELETE SET NULL
);
