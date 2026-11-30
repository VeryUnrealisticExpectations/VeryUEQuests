package dev.veryue.vuequests.models.criteria;

public abstract class Criteria<T> {


    // And Criteria // ALL of
    // Not Criteria // NONE of
    // Or Criteria  // Any Of
    // Exact Criteria // single entry



    // how does this work?

    // Criteria are stored on the actual objective, so do you need to make a new Criteria codec based on what is there? probably...

    // how should this look?

    // right now it's just

    // key: value

    // so it looks like

    /*
    criteria: {
        "type": "exact"
        "value": value


    }
    criteria: {
        "type": "and"
        "value": [
            {
            type" "and"
            "value": [
                entry
                entry
                entry

            ]

            }

        ]

    }

    [
        {
         "type": "anyOf"

        }

    ]


     */

    // Criteria has a type (register it
    // Criteria has a value, and the value changes based on the type it is. which is fine
    // Criteria can be nested (should be limited to a certain depth... no need to do and >16 times surely...
    // It needs to be fast, it needs to have very little memory impact, how do we do that? flatten it to the most basic shape afterwards? put it into a map? idk
    // How does an AllOf Criteria work? AllOf would probably only work for dataComponents, so... meh
    // Maybe we dont even add an AllOf Criteria? How do you even do DataComponents?


    public boolean meetsCriteria(T value) {

    }

}
