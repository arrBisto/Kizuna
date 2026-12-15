# Domain 7: Math, Physics & Constraint Solvers
- Route exact arithmetic & expressions through ExprTk (or recursive-descent JVM fallback when unlinked).
- Route SMT/SAT constraints through Z3 (`QF_LIA`, `QF_LRA`, `QF_BV`).
- Use Eigen3 / Hamilton unit quaternions for gimbal-free 144Hz avatar head & eye bone rotation.
- Use OpenSSL BIGNUM for arbitrary-precision modular exponentiation, GCD, and primality checks.
