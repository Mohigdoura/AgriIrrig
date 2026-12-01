MERGE INTO crops AS catalog
USING (VALUES ('TOMATO', 'Tomato', 5.00), ('WHEAT', 'Wheat', 4.00))
    AS demo(crop_code, name, daily_water_requirement_mm)
ON catalog.crop_code = demo.crop_code
WHEN NOT MATCHED THEN
    INSERT (crop_code, name, daily_water_requirement_mm)
    VALUES (demo.crop_code, demo.name, demo.daily_water_requirement_mm);
