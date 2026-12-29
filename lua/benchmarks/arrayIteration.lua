-- Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
-- Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.

-- Run with lua5.1, lua5.3 or luau. Timings are descriptive, never pass/fail thresholds.
-- Mirror LuaArrayRuntime's logical length and metatable, including missing-key lookup.
local arrayMT = {
    __index = function(a, key)
        if key == "size" then return a.n end
        return nil
    end,
    __newindex = function(a, key, value)
        if key == "size" then error("Array size is read-only") end
        rawset(a, key, value)
    end,
}

-- Each visited slot contributes a positive amount, even when nil or false.
local function numeric(a)
    local sum = 0
    for i = 1, a.n do
        sum = sum + (a[i] or 1)
    end
    return sum
end

local function native(a)
    local sum = 0
    for _, value in ipairs(a) do
        sum = sum + (value or 1)
    end
    return sum
end

local function advance(a, i)
    i = i + 1
    if i <= a.n then return i, a[i] end
    return nil
end

local function ordinal(a)
    local sum = 0
    for _, value in advance, a, 0 do
        sum = sum + (value or 1)
    end
    return sum
end

-- Bound the dense prefix, then resume at the first missing key.
local function hybrid(a)
    local sum, last, n = 0, 0, a.n
    if n == 0 then return 0 end
    for i, value in ipairs(a) do
        last = i
        sum = sum + (value or 1)
        if i == n then return sum end
    end
    for i = last + 1, n do
        sum = sum + (a[i] or 1)
    end
    return sum
end

local function generalized(a)
    local sum = 0
    for _, value in a do
        sum = sum + (value or 1)
    end
    return sum
end

local luau = _VERSION == "Luau"
local function check(a, expected, prefix)
    setmetatable(a, arrayMT)
    assert(numeric(a) == expected)
    assert(ordinal(a) == expected)
    assert(hybrid(a) == expected)
    assert(native(a) == prefix)
end

check({ n = 0 }, 0, 0)
check({ n = 0, 9 }, 0, 9)
check({ n = 3, 2, false, 4 }, 7, 7)
check({ n = 4, nil, 2, 3, nil }, 7, 0)
check({ n = 4, 2, nil, 3, nil }, 7, 2)
check({ n = 3, 2, 3, nil }, 6, 5)
check({ n = 2, 2, 3, 7 }, 5, 12)
if luau then
    -- Generalized iteration includes the n field even on a dense KArray.
    assert(generalized(setmetatable({ n = 2, 2, 3 }, arrayMT)) == 7)
end

local function run(kernel, a, repetitions, expected)
    local total = 0
    local start = os.clock()
    for _ = 1, repetitions do
        total = total + kernel(a)
    end
    local elapsed = os.clock() - start
    assert(total == repetitions * expected)
    return elapsed
end

local function measure(label, a, n, expected, kernels)
    local repetitions = math.floor(524288 / n)
    local samples = {}
    for i, kernel in ipairs(kernels) do
        samples[i] = {}
        run(kernel[2], a, math.floor(repetitions / 8), expected)
    end
    -- Rotate the first kernel to distribute timing drift across candidates.
    for round = 1, 12 do
        for offset = 0, #kernels - 1 do
            local i = (round + offset - 1) % #kernels + 1
            samples[i][round] = run(kernels[i][2], a, repetitions, expected) * 1e9 / (n * repetitions)
        end
    end
    for i, kernel in ipairs(kernels) do
        local times = samples[i]
        table.sort(times)
        print(string.format("%s,%d,%s,%.2f,%.2f,%.2f", label, n, kernel[1],
            (times[6] + times[7]) / 2, times[1], times[12]))
    end
end

print("layout,size,loop,median_ns_per_slot,min_ns_per_slot,max_ns_per_slot")
for _, n in ipairs({ 16, 4096 }) do
    local a, expected = {}, 0
    for i = 1, n do
        a[i] = i % 31 + 2
        expected = expected + a[i]
    end
    if luau then
        -- Metadata-free native sequences only. Never substitute this for KArray traversal.
        measure("native", a, n, expected, { {"ipairs", native}, {"generalized", generalized} })
    end
    a.n = n
    setmetatable(a, arrayMT)
    measure("dense", a, n, expected, {
        {"numeric", numeric}, {"ipairs", native}, {"ordinal", ordinal}, {"hybrid", hybrid},
    })
    for i = 4, n, 4 do
        expected = expected - a[i] + 1
        a[i] = nil
    end
    measure("nullable", a, n, expected, {
        {"numeric", numeric}, {"ordinal", ordinal}, {"hybrid", hybrid},
    })
end
