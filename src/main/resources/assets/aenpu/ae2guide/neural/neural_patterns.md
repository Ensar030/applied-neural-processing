---
navigation:
  parent: neural/neural-index.md
  title: Neural Patterns
  icon: aenpu:neural_pattern
  position: 30
categories:
- neural processing
item_ids:
- aenpu:blank_neural_pattern
- aenpu:neural_pattern
---

# Neural Patterns

<Row gap="12">
<ItemImage id="aenpu:blank_neural_pattern" scale="4" />
<ItemImage id="aenpu:neural_pattern" scale="4" />
</Row>

A Neural Pattern is a pattern that holds a whole recipe tree: up to 256 steps in one item. Each step inside is a
normal AE2 processing or crafting [pattern](ae2:items-blocks-machines/patterns.md).

* The **Blank Neural Pattern** is crafted. The <ItemLink id="aenpu:neural_encoding_terminal" /> takes it from the
  network when it encodes.
* The **Neural Pattern** only comes out of the Encoding Terminal. It is not in the creative tab or JEI, just like the
  encoded AE2 patterns.

<Recipe id="aenpu:crafting/blank_neural_pattern" />

## Using a Neural Pattern

* Put it into a <ItemLink id="aenpu:neural_cortex" />. All its steps become available to the crafting CPU.
* The tooltip shows how many steps it contains.
* With JEI, hover over the pattern and press **R** to see every step: its inputs, outputs and the machine.
* The pattern also stores the plan it was made from. The Cortex can show that plan read-only, and the Encoding
  Terminal can load it again to change it. To edit one, right-click the Encoding Terminal with the pattern in your
  hand.
