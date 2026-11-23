ALTER TABLE employee_documents
    ADD COLUMN qualification_id BIGINT;

ALTER TABLE employee_documents
    ADD CONSTRAINT fk_document_qualification
    FOREIGN KEY (qualification_id) REFERENCES qualifications(id);

CREATE INDEX idx_document_employee_qualification
    ON employee_documents(employee_id, qualification_id);
