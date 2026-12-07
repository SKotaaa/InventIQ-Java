CREATE TABLE stock_history (
    id VARCHAR(36) NOT NULL,
    user_id VARCHAR(36) NOT NULL,
    product_id VARCHAR(36) NOT NULL,
    previous_stock INT NOT NULL,
    new_stock INT NOT NULL,
    delta INT NOT NULL,
    reason VARCHAR(255) NOT NULL,
    recorded_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_stock_history PRIMARY KEY (id),
    CONSTRAINT fk_stock_history_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_stock_history_product FOREIGN KEY (product_id) REFERENCES products (id) ON DELETE CASCADE
);

CREATE INDEX idx_products_user_category ON products (user_id, category);
CREATE INDEX idx_products_user_status ON products (user_id, status);
CREATE INDEX idx_activities_user_timestamp ON activities (user_id, timestamp);
CREATE INDEX idx_sales_user_date ON sales (user_id, date);
CREATE INDEX idx_predictions_user_created ON predictions (user_id, created_at);
CREATE INDEX idx_stock_history_product_recorded ON stock_history (product_id, recorded_at);
