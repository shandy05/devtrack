
package com.devtrack.enums;

public enum DefectActivityType {

    // A new defect was reported.
    CREATED,

    // A defect was assigned for the first time.
    ASSIGNED,

    // An existing assignment was changed.
    REASSIGNED,

    // A defect moved to another lifecycle status.
    STATUS_CHANGED

}
