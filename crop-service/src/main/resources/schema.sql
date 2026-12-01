CREATE TABLE IF NOT EXISTS crops (
    crop_code VARCHAR(50) PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    daily_water_requirement_mm DECIMAL(6, 2) NOT NULL CHECK (daily_water_requirement_mm > 0)
);
