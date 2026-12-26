package org.atypical.carabassa.indexer.rdbms.entity;

import org.atypical.carabassa.core.model.BoundingBox;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;

@Entity
@Table(name = "BOUNDING_BOX")
@SequenceGenerator(name = "bbox_id_gen", sequenceName = "bbox_sequence", allocationSize = 1)
public class BoundingBoxEntity implements BoundingBox {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO, generator = "bbox_id_gen")
    private Long id;

    @Column(nullable = false)
    private int minX;

    @Column(nullable = false)
    private int minY;

    @Column(nullable = false)
    private int width;

    @Column(nullable = false)
    private int height;

    public BoundingBoxEntity() {
        super();
    }

    public BoundingBoxEntity(BoundingBox boundingBox) {
        super();
        this.minX = boundingBox.getMinX();
        this.minY = boundingBox.getMinY();
        this.width = boundingBox.getWidth();
        this.height = boundingBox.getHeight();
    }

    public int getMinX() {
        return minX;
    }

    public void setMinX(int minX) {
        this.minX = minX;
    }

    public int getMinY() {
        return minY;
    }

    public void setMinY(int minY) {
        this.minY = minY;
    }

    public int getWidth() {
        return width;
    }

    public void setWidth(int width) {
        this.width = width;
    }

    public int getHeight() {
        return height;
    }

    public void setHeight(int height) {
        this.height = height;
    }

}
