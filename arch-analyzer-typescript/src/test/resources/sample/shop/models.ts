export class Product {
    sku: string;
    price: number;
    stock: number;

    constructor(sku: string, price: number, stock: number) {
        this.sku = sku;
        this.price = price;
        this.stock = stock;
    }

    get label(): string {
        return this.sku;
    }

    get unitPrice(): number {
        return this.price;
    }

    inStock(): boolean {
        return this.stock > 0;
    }
}

/**
 * A customer of the shop.
 *
 * It only carries state and hands it out again, which is what makes it a
 * data class.
 */
export class Customer {
    name: string;
    email: string;
    city: string;
    orders: Order[];
    credit: number;

    constructor(name: string, email: string, city: string, orders: Order[], credit: number) {
        this.name = name;
        this.email = email;
        this.city = city;
        this.orders = orders;
        this.credit = credit;
    }

    getName(): string {
        return this.name;
    }

    getEmail(): string {
        return this.email;
    }

    getCity(): string {
        return this.city;
    }

    getCredit(): number {
        return this.credit;
    }
}

export class Order {
    customer: Customer;
    product: Product;
    quantity: number;
    total: number;
    paid: boolean;

    constructor(customer: Customer, product: Product, quantity: number) {
        this.customer = customer;
        this.product = product;
        this.quantity = quantity;
        this.total = product.price * quantity;
        this.paid = false;
    }

    recalculate(): void {
        this.total = this.product.price * this.quantity;
    }
}
