package dev.veryue.citaoub.plan;

import java.util.List;

public record Plan(List<Module> modules, List<Column> columns, int rise, Module approach) {
}
